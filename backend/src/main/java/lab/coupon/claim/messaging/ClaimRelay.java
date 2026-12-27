package lab.coupon.claim.messaging;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lab.coupon.common.keys.ActivityKeys;
import lab.coupon.coupon.dto.ClaimEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
public class ClaimRelay {
    static final String GROUP = "coupon-relay";
    private static final int BATCH = 20;
    private static final Duration IDLE = Duration.ofSeconds(15);
    private static final Logger log = LoggerFactory.getLogger(ClaimRelay.class);
    private static final RedisScript<Long> ENSURE_GROUP = RedisScript.of("""
            if redis.call('TYPE', KEYS[1]).ok ~= 'stream' then return 0 end
            local result = redis.pcall('XGROUP', 'CREATE', KEYS[1], ARGV[1], '0-0')
            if type(result) == 'table' and result.err and not string.find(result.err, 'BUSYGROUP', 1, true) then
                return result
            end
            return 1
            """, Long.class);
    private final String consumerName = UUID.randomUUID().toString();
    private final StringRedisTemplate redis;
    private final ClaimPublisher publisher;

    ClaimRelay(StringRedisTemplate redis, ClaimPublisher publisher) {
        this.redis = redis;
        this.publisher = publisher;
    }

    public void poll() {
        try (Cursor<String> keys = redis.scan(ScanOptions.scanOptions().match("coupon:{*}:events").count(100).build())) {
            while (keys.hasNext()) {
                String key = keys.next();
                try {
                    relay(key);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Exception failure) {
                    log.warn("Claim relay will retry stream {} ({})", key, failure.getClass().getSimpleName());
                }
            }
        }
    }

    private void relay(String key) throws Exception {
        Long groupReady = redis.execute(ENSURE_GROUP,
                List.of(key), // KEYS[1]
                GROUP         // ARGV[1]
        );
        if (!Long.valueOf(1).equals(groupReady)) {
            return;
        }

        // 先接手逾時未確認的事件，再讀取新事件。
        StreamOperations<String, String, String> stream = redis.opsForStream();
        PendingMessages pending = stream.pending(key, GROUP, Range.unbounded(), BATCH, IDLE);
        List<RecordId> ids = new ArrayList<>();
        for (PendingMessage message : pending) {
            ids.add(message.getId());
        }
        if (!ids.isEmpty()) {
            List<MapRecord<String, String, String>> reclaimed = stream.claim(
                    key, GROUP, consumerName, IDLE, ids.toArray(RecordId[]::new)
            );
            if (!forward(stream, key, reclaimed)) {
                return;
            }
        }

        List<MapRecord<String, String, String>> records = stream.read(Consumer.from(GROUP, consumerName),
                StreamReadOptions.empty().count(BATCH), StreamOffset.create(key, ReadOffset.lastConsumed()));
        if (records != null) {
            forward(stream, key, records);
        }
    }

    private boolean forward(StreamOperations<String, String, String> stream, String key,
                         List<MapRecord<String, String, String>> records) throws Exception {
        for (MapRecord<String, String, String> record : records) {
            ClaimEvent event;
            try {
                event = readEvent(key, record);
            } catch (IllegalArgumentException malformed) {
                // 保留異常事件待人工處理，同批的其他有效事件可以繼續轉送。
                log.warn("Invalid claim event in stream {} at {}", key, record.getId());
                continue;
            }
            String trace = record.getValue().get("traceId");
            try {
                publisher.publish(event, trace);
            } catch (InterruptedException interrupted) {
                throw interrupted;
            } catch (Exception failure) {
                log.atWarn().addKeyValue("trace.id", trace).addKeyValue("activity.id", event.activityId())
                        .addKeyValue("event.id", event.streamEventId())
                        .addKeyValue("error.type", failure.getClass().getName()).log("Claim publication will retry");
                return false;
            }
            log.atDebug().addKeyValue("trace.id", trace).addKeyValue("activity.id", event.activityId())
                    .addKeyValue("event.id", event.streamEventId()).log("Claim publication confirmed");
            // 只確認已轉送的事件，保留 Stream entry 供原本的重送與完整性檢查。
            stream.acknowledge(key, GROUP, record.getId());
        }
        return true;
    }

    private static ClaimEvent readEvent(String key, MapRecord<String, String, String> record) {
        String activityId = record.getValue().get("activityId");
        String accountId = record.getValue().get("accountId");
        if (activityId == null || accountId == null) {
            throw new IllegalArgumentException("Missing claim fields");
        }
        ClaimEvent event = new ClaimEvent(UUID.fromString(activityId), UUID.fromString(accountId),
                record.getId().getValue());
        if (!key.equals(ActivityKeys.events(event.activityId()))) {
            throw new IllegalArgumentException("Claim activity does not match stream key");
        }
        return event;
    }
}

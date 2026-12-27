package lab.coupon.claim.redis;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lab.coupon.activity.dto.ClaimWindow;
import lab.coupon.claim.dto.ClaimRequest;
import lab.coupon.common.keys.ActivityKeys;
import lab.coupon.observability.RequestTrace;
import org.slf4j.MDC;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
public class ClaimStock {
    private final StringRedisTemplate redis;

    public ClaimStock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    private static final RedisScript<Long> RATE =
            RedisScript.of(new ClassPathResource("redis/claim-rate.lua"), Long.class);
    private static final RedisScript<String> CLAIM =
            RedisScript.of(new ClassPathResource("redis/claim.lua"), String.class);

    public long retryAfterMillis(ClaimRequest request, int limit, long windowMs) {
        String key = ActivityKeys.prefix(request.activityId()) + "rate:" + request.accountId();
        Long result = redis.execute(RATE,
                List.of(key),            // KEYS[1]
                Integer.toString(limit), // ARGV[1]
                Long.toString(windowMs)  // ARGV[2]
        );
        if (result == null) {
            throw new IllegalStateException("Missing rate script result");
        }
        return result;
    }

    public String reserve(ClaimRequest request, ClaimWindow activity) {
        UUID id = activity.id();
        return redis.execute(CLAIM,
                List.of(
                        ActivityKeys.stock(id),  // KEYS[1]
                        ActivityKeys.claims(id), // KEYS[2]
                        ActivityKeys.events(id)  // KEYS[3]
                ),
                request.accountId().toString(),                   // ARGV[1]
                request.idempotencyKey(),                         // ARGV[2]
                request.activityId().toString(),                  // ARGV[3]
                micros(activity.startsAt()),                      // ARGV[4]
                micros(activity.endsAt()),                        // ARGV[5]
                Integer.toString(activity.total()),               // ARGV[6]
                activity.state(),                                 // ARGV[7]
                Objects.toString(MDC.get(RequestTrace.FIELD), "") // ARGV[8]
        );
    }

    private static String micros(Instant time) {
        return Long.toString(Math.addExact(Math.multiplyExact(time.getEpochSecond(), 1_000_000),
                time.getNano() / 1_000));
    }
}

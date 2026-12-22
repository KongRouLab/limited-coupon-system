package lab.coupon.activity;

import java.util.List;
import java.util.OptionalInt;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
class ActivityStock {
    private final StringRedisTemplate redis;

    ActivityStock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    // 大括號內的活動 ID 是 Redis Cluster 的 hash tag。
    // 同一活動的庫存、領取紀錄與 Stream 都在同一個 slot，Lua 才能一起操作。
    static String key(UUID id) {
        return "coupon:{" + id + "}:stock";
    }

    boolean initializeOnce(UUID id, int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Stock must be positive");
        try {
            return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(id), Integer.toString(quantity)));
        } catch (DataAccessException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stock unavailable", failure);
        }
    }

    // MGET 依輸入順序回傳庫存，讓呼叫端可用索引對回活動。
    // 鍵不存在或型別並非字串時，該位置回傳 null。
    List<String> read(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        try {
            return redis.opsForValue().multiGet(ids.stream().map(ActivityStock::key).toList());
        } catch (DataAccessException failure) {
            // 連線或指令失敗時無法判定個別庫存鍵是否遺失，因此回傳 503，不在這裡暫停活動。
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stock unavailable", failure);
        }
    }

    static OptionalInt parseRemaining(String value, int total) {
        if (value == null) return OptionalInt.empty();
        try {
            int count = Integer.parseInt(value);
            if (count < 0 || count > total || !Integer.toString(count).equals(value)) {
                return OptionalInt.empty();
            }
            return OptionalInt.of(count);
        } catch (NumberFormatException invalidStock) {
            return OptionalInt.empty();
        }
    }
}

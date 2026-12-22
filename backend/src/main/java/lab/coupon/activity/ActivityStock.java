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

    // Keep related activity keys in the same Redis Cluster slot for Phase 4 Lua.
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

    // MGET preserves input order and returns null for missing or non-string keys.
    List<String> read(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        try {
            return redis.opsForValue().multiGet(ids.stream().map(ActivityStock::key).toList());
        } catch (DataAccessException failure) {
            // A transport failure is not proof that individual keys were lost.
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

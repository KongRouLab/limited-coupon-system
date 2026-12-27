package lab.coupon.activity.redis;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.common.keys.ActivityKeys;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ActivityStock {
    private final StringRedisTemplate redis;

    public ActivityStock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean initializeOnce(UUID id, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Stock must be positive");
        }
        try {
            return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(ActivityKeys.stock(id), Integer.toString(quantity)));
        } catch (DataAccessException failure) {
            throw new BusinessException(BusinessException.Reason.UNAVAILABLE, "Stock unavailable", failure);
        }
    }

    // MGET 依輸入順序回傳庫存，讓呼叫端可用索引對回活動。
    // 鍵不存在或型別並非字串時，該位置回傳 null。
    public List<String> read(List<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        try {
            return redis.opsForValue().multiGet(ids.stream().map(ActivityKeys::stock).toList());
        } catch (DataAccessException failure) {
            // 連線或指令失敗時無法判定個別庫存鍵是否遺失，因此回傳 503，不在這裡暫停活動。
            throw new BusinessException(BusinessException.Reason.UNAVAILABLE, "Stock unavailable", failure);
        }
    }

    public static OptionalInt parseRemaining(String value, int total) {
        if (value == null) {
            return OptionalInt.empty();
        }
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

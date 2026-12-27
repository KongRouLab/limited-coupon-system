package lab.coupon.claim.redis;

import java.util.Optional;
import java.util.UUID;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.common.keys.ActivityKeys;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ClaimReceiptStore {
    private final StringRedisTemplate redis;

    public ClaimReceiptStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Optional<String> pendingEvent(UUID activity, UUID account) {
        try {
            Object stored = redis.opsForHash().get(ActivityKeys.claims(activity), account.toString());
            if (!(stored instanceof String receipt)) {
                return Optional.empty();
            }
            int separator = receipt.indexOf(':');
            if (separator < 0) {
                throw new BusinessException(BusinessException.Reason.UNAVAILABLE);
            }
            String eventId = receipt.substring(separator + 1);
            if (!eventId.matches("[0-9]{1,20}-[0-9]{1,20}")
                    || redis.opsForStream().range(ActivityKeys.events(activity), Range.closed(eventId, eventId)).isEmpty()) {
                throw new BusinessException(BusinessException.Reason.UNAVAILABLE);
            }
            return Optional.of(eventId);
        } catch (DataAccessException failure) {
            throw new BusinessException(BusinessException.Reason.UNAVAILABLE, "Claim status unavailable", failure);
        }
    }
}

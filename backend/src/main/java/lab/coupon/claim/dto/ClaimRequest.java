package lab.coupon.claim.dto;

import java.util.UUID;
import java.util.regex.Pattern;
import lab.coupon.common.exception.BusinessException;

public record ClaimRequest(UUID activityId, UUID accountId, String idempotencyKey) {
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9._~-]{1,128}");

    public ClaimRequest {
        if (idempotencyKey == null || !KEY.matcher(idempotencyKey).matches()) {
            throw new BusinessException(BusinessException.Reason.INVALID_INPUT, "Invalid Idempotency-Key");
        }
    }
}

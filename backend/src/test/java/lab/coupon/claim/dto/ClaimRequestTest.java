package lab.coupon.claim.dto;

import java.util.UUID;
import lab.coupon.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClaimRequestTest {
    private final UUID activity = UUID.randomUUID();
    private final UUID account = UUID.randomUUID();

    @Test void acceptsAndPreservesRetryKey() {
        ClaimRequest request = new ClaimRequest(activity, account, "retry-1");
        assertEquals("retry-1", request.idempotencyKey());
        assertEquals(account, request.accountId());
    }

    @Test void rejectsMissingMalformedAndOversizedKeys() {
        for (String key : new String[]{null, "", "two words", "x".repeat(129)}) {
            BusinessException error = assertThrows(BusinessException.class,
                    () -> new ClaimRequest(activity, account, key));
            assertEquals(BusinessException.Reason.INVALID_INPUT, error.reason());
        }
    }
}

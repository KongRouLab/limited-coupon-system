package lab.coupon.claim.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClaimServiceTest {
    @Test void queuedHasStableEventId() {
        assertEquals(new ClaimService.Result(ClaimService.Outcome.QUEUED, "QUEUED", "123-0", 0),
                ClaimService.response("QUEUED:123-0"));
    }

    @Test void soldOutIsRejected() {
        assertEquals(ClaimService.Outcome.REJECTED, ClaimService.response("SOLD_OUT").status());
    }

    @Test void unavailableIsRetryable() {
        assertEquals(ClaimService.Outcome.UNAVAILABLE, ClaimService.response("UNAVAILABLE").status());
        assertEquals(ClaimService.Outcome.UNAVAILABLE, ClaimService.response(null).status());
    }
}

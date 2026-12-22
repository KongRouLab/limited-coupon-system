package lab.coupon.activity;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;

class ClaimServiceTest {
    @Test void queuedHasStableEventId() {
        assertEquals(new ClaimService.Result(HttpStatus.ACCEPTED, "QUEUED", "123-0", 0),
                ClaimService.response("QUEUED:123-0"));
    }

    @Test void soldOutIsAConflict() {
        assertEquals(HttpStatus.CONFLICT, ClaimService.response("SOLD_OUT").status());
    }

    @Test void unavailableIsRetryable() {
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ClaimService.response("UNAVAILABLE").status());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ClaimService.response(null).status());
    }
}

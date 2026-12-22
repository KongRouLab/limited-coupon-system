package lab.coupon.activity;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class ClaimRequestTest {
    private final UUID activity = UUID.randomUUID();
    private final UUID account = UUID.randomUUID();

    @Test void acceptsAndPreservesRetryKey() {
        ClaimRequest request = ClaimRequest.from(activity, account.toString(), "retry-1");
        assertEquals(new ClaimRequest(activity, account, "retry-1"), request);
    }

    @Test void rejectsMissingMalformedAndOversizedKeys() {
        for (String key : new String[]{null, "", "two words", "x".repeat(129)}) {
            ResponseStatusException error = assertThrows(ResponseStatusException.class,
                    () -> ClaimRequest.from(activity, account.toString(), key));
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        }
    }

    @Test void rejectsSubjectThatIsNotAnAccountId() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> ClaimRequest.from(activity, "not-a-uuid", "retry-1"));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatusCode());
    }
}

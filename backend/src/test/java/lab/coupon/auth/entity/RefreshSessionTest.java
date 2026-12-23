package lab.coupon.auth.entity;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RefreshSessionTest {
    private final Instant now = Instant.parse("2026-12-22T00:00:00Z");
    private final UUID account = UUID.randomUUID();
    private final RefreshSession session = new RefreshSession(new byte[]{1}, account, new byte[]{2}, now);

    @Test void rejectsAtExactExpiry() {
        assertTrue(session.activeAt(now.plusSeconds(604799)));
        assertFalse(session.activeAt(now.plusSeconds(604800)));
    }

    @Test void rotationRestartsSevenDaysForSameAccount() {
        session.rotate(new byte[]{3}, now.plusSeconds(60));
        assertEquals(account, session.accountId());
        assertTrue(session.activeAt(now.plusSeconds(604800)));
        assertFalse(session.activeAt(now.plusSeconds(604860)));
    }
}

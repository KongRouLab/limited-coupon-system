package lab.coupon.activity.entity;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static lab.coupon.activity.entity.CouponActivity.Period.*;
import static org.junit.jupiter.api.Assertions.*;

class CouponActivityTest {
    private final Instant start = Instant.parse("2026-12-22T00:00:00Z");
    private final Instant end = start.plusSeconds(60);

    private CouponActivity activity(int total, int amount) {
        return new CouponActivity(UUID.randomUUID(), "優惠", total, start, end, amount);
    }

    @Test void startIncludedAndEndExcluded() {
        CouponActivity activity = activity(10, 100);
        assertEquals(UPCOMING, activity.period(start.minusNanos(1)));
        assertEquals(ACTIVE, activity.period(start));
        assertEquals(ACTIVE, activity.period(end.minusNanos(1)));
        assertEquals(ENDED, activity.period(end));
    }

    @Test void rejectsInvalidQuantitiesAndTimes() {
        assertThrows(IllegalArgumentException.class, () -> activity(0, 100));
        assertThrows(IllegalArgumentException.class, () -> activity(-1, 100));
        assertThrows(IllegalArgumentException.class, () -> activity(10, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new CouponActivity(UUID.randomUUID(), "優惠", 10, start, start, 100));
    }

    @Test void pausedStockRequiresReconciliation() {
        CouponActivity activity = activity(10, 100);
        activity.markReady();
        activity.pause();
        assertThrows(IllegalStateException.class, activity::markReady);
        assertNull(activity.view(start, null).remaining());
    }
}

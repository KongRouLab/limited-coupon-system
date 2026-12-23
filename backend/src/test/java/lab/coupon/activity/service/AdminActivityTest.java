package lab.coupon.activity.service;

import java.time.Instant;
import lab.coupon.activity.dto.ActivityInput;
import lab.coupon.activity.entity.CouponActivity;
import lab.coupon.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdminActivityTest {
    @Test void draftEditAndPublishKeepStockUninitialized() {
        CouponActivity draft = CouponActivity.draft("A", 3, Instant.EPOCH, Instant.EPOCH.plusSeconds(60), 20);
        assertFalse(draft.published());
        draft.revise(CouponActivity.draft("B", 7, Instant.EPOCH, Instant.EPOCH.plusSeconds(90), 40));
        draft.publish();
        assertEquals(7, draft.remaining());
        assertEquals(CouponActivity.StockState.NEW, draft.state());
        assertThrows(IllegalStateException.class, () -> draft.revise(draft));
    }

    @Test void rejectsWindowBelowDatabasePrecision() {
        ActivityInput input = new ActivityInput("A", 1, 1, Instant.EPOCH,
                Instant.EPOCH.plusNanos(1), 0);
        assertThrows(BusinessException.class, () -> AdminActivityService.draft(input));
    }
}

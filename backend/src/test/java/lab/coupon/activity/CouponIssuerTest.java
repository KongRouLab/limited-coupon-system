package lab.coupon.activity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CouponIssuerTest {
    private final UUID activityId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final ClaimEvent event = new ClaimEvent(activityId, accountId, "123-0");
    private final CouponActivity activity = new CouponActivity(activityId, "測試", 1,
            Instant.EPOCH, Instant.EPOCH.plusSeconds(60), 50);

    @Test void delayedEventIssuesAndRedeliveryDoesNotDeductAgain() {
        ActivityRepository activities = mock(ActivityRepository.class, withSettings().mockMaker(MockMakers.PROXY));
        IssuedCouponRepository coupons = mock(IssuedCouponRepository.class, withSettings().mockMaker(MockMakers.PROXY));
        when(activities.findLockedById(activityId)).thenReturn(Optional.of(activity));
        when(coupons.findByActivityIdAndAccountId(activityId, accountId))
                .thenReturn(Optional.empty(), Optional.of(new IssuedCoupon(activityId, accountId, "123-0", Instant.EPOCH)));
        CouponIssuer issuer = new CouponIssuer(activities, coupons);

        issuer.issue(event);
        issuer.issue(event);

        assertEquals(0, activity.remaining());
        verify(coupons, times(1)).save(any(IssuedCoupon.class));
    }

    @Test void distinctEventForSameAccountDoesNotChangeStock() {
        ActivityRepository activities = mock(ActivityRepository.class, withSettings().mockMaker(MockMakers.PROXY));
        IssuedCouponRepository coupons = mock(IssuedCouponRepository.class, withSettings().mockMaker(MockMakers.PROXY));
        when(activities.findLockedById(activityId)).thenReturn(Optional.of(activity));
        when(coupons.findByActivityIdAndAccountId(activityId, accountId))
                .thenReturn(Optional.of(new IssuedCoupon(activityId, accountId, "124-0", Instant.EPOCH)));

        assertThrows(IllegalStateException.class, () -> new CouponIssuer(activities, coupons).issue(event));
        assertEquals(1, activity.remaining());
        verify(coupons, never()).save(any());
    }

    @Test void eventPayloadRoundTrips() {
        assertEquals(event, ClaimPublisher.decode(ClaimPublisher.encode(event)));
        assertThrows(IllegalArgumentException.class, () -> ClaimPublisher.decode("broken"));
    }
}

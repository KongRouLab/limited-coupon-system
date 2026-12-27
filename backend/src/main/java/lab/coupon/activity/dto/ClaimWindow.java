package lab.coupon.activity.dto;

import java.time.Instant;
import java.util.UUID;
import lab.coupon.activity.entity.CouponActivity;

public record ClaimWindow(
        UUID id,
        Instant startsAt,
        Instant endsAt,
        int total,
        String state,
        long version
) {
    public static ClaimWindow from(CouponActivity activity) {
        return new ClaimWindow(
                activity.id(),
                activity.startsAt(),
                activity.endsAt(),
                activity.total(),
                activity.state().name(),
                activity.version()
        );
    }
}

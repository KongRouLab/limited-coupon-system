package lab.coupon.activity.dto;

import java.time.Instant;
import java.util.UUID;
import lab.coupon.activity.entity.CouponActivity;

public record ActivityView(
        UUID id,
        String title,
        int total,
        int faceValueTwd,
        Instant startsAt,
        Instant endsAt,
        CouponActivity.Period period,
        Integer remaining,
        boolean stockKnown
) {}

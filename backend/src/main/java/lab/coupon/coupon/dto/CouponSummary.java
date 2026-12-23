package lab.coupon.coupon.dto;

import java.time.Instant;
import java.util.UUID;
import lab.coupon.coupon.entity.CouponStatus;

public record CouponSummary(UUID id, UUID activityId, String title, int faceValueTwd,
                     Instant issuedAt, Instant expiresAt, CouponStatus status) {}

package lab.coupon.activity;

import java.time.Instant;
import java.util.UUID;

record CouponSummary(UUID id, UUID activityId, String title, int faceValueTwd,
                     Instant issuedAt, Instant expiresAt, CouponStatus status) {}

package lab.coupon.coupon.entity;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CouponStatusTest {
    private final Instant expiry = Instant.parse("2026-12-29T00:00:00Z");

    @Test void issuanceStartsSevenDayValidity() {
        Instant issuedAt = Instant.parse("2026-12-22T00:00:00Z");
        IssuedCoupon coupon = new IssuedCoupon(UUID.randomUUID(), UUID.randomUUID(), "123-0", issuedAt);
        assertEquals(expiry, coupon.expiresAt());
    }

    @Test void redemptionRejectsExpiredAndPreviouslyUsedCoupons() {
        IssuedCoupon coupon = new IssuedCoupon(UUID.randomUUID(), UUID.randomUUID(), "123-0",
                Instant.parse("2026-12-22T00:00:00Z"));
        org.junit.jupiter.api.Assertions.assertFalse(coupon.markUsed(expiry));
        org.junit.jupiter.api.Assertions.assertTrue(coupon.markUsed(expiry.minusNanos(1)));
        org.junit.jupiter.api.Assertions.assertFalse(coupon.markUsed(expiry.minusNanos(1)));
    }

    @Test void unusedCouponExpiresAtExactBoundary() {
        assertEquals(CouponStatus.UNUSED, CouponStatus.UNUSED.effectiveAt(expiry, expiry.minusNanos(1)));
        assertEquals(CouponStatus.EXPIRED, CouponStatus.UNUSED.effectiveAt(expiry, expiry));
    }

    @Test void usedCouponStaysUsedAfterExpiration() {
        assertEquals(CouponStatus.USED, CouponStatus.USED.effectiveAt(expiry, expiry.plusSeconds(1)));
    }

    @Test void expiredCouponRemainsExpired() {
        assertEquals(CouponStatus.EXPIRED, CouponStatus.EXPIRED.effectiveAt(expiry, expiry));
    }
}

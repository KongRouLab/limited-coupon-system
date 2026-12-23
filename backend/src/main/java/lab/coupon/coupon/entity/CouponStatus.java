package lab.coupon.coupon.entity;

import java.time.Instant;

public enum CouponStatus {
    UNUSED, USED, EXPIRED;

    public CouponStatus effectiveAt(Instant expiresAt, Instant now) {
        // 排程寫回以前，查詢仍應依到期時間顯示已過期。
        return this == UNUSED && !now.isBefore(expiresAt) ? EXPIRED : this;
    }
}

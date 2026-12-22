package lab.coupon.activity;

import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CouponExpiration {
    private final IssuedCouponRepository coupons;

    CouponExpiration(IssuedCouponRepository coupons) {
        this.coupons = coupons;
    }

    @Transactional
    @Scheduled(fixedDelayString = "${coupon.expiration.poll-ms:60000}")
    public void expireDueCoupons() {
        // 在 SQL 的條件內檢查仍未使用，重跑排程也不會覆蓋已使用的券。
        coupons.expireUnused(Instant.now(), CouponStatus.UNUSED, CouponStatus.EXPIRED);
    }
}

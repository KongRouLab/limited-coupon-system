package lab.coupon.coupon.service;

import java.time.Instant;
import lab.coupon.coupon.entity.CouponStatus;
import lab.coupon.coupon.repository.IssuedCouponRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponExpiration {
    private final IssuedCouponRepository coupons;

    CouponExpiration(IssuedCouponRepository coupons) {
        this.coupons = coupons;
    }

    @Transactional
    public int expireDueCoupons() {
        // 在 SQL 的條件內檢查仍未使用，重跑排程也不會覆蓋已使用的券。
        return coupons.expireUnused(Instant.now(), CouponStatus.UNUSED, CouponStatus.EXPIRED);
    }
}

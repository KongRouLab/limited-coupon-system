package lab.coupon.activity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CouponRedemption {
    private final IssuedCouponRepository coupons;
    private final ActivityRepository activities;

    CouponRedemption(IssuedCouponRepository coupons, ActivityRepository activities) {
        this.coupons = coupons;
        this.activities = activities;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public int use(UUID accountId, UUID couponId) {
        IssuedCoupon coupon = coupons.findLockedByIdAndAccountId(couponId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Coupon not found"));
        // 取得鎖後才讀時間，避免等待鎖時跨過到期界線。
        if (!coupon.markUsed(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Coupon is no longer usable");
        }
        return activities.findById(coupon.activityId()).orElseThrow().faceValueTwd();
    }
}

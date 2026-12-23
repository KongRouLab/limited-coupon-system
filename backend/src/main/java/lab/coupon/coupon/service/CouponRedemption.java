package lab.coupon.coupon.service;

import java.time.Instant;
import java.util.UUID;
import lab.coupon.activity.service.ActivityInventoryService;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.coupon.entity.IssuedCoupon;
import lab.coupon.coupon.repository.IssuedCouponRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponRedemption {
    private final IssuedCouponRepository coupons;
    private final ActivityInventoryService activities;

    CouponRedemption(IssuedCouponRepository coupons, ActivityInventoryService activities) {
        this.coupons = coupons;
        this.activities = activities;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public int use(UUID accountId, UUID couponId) {
        IssuedCoupon coupon = coupons.findLockedByIdAndAccountId(couponId, accountId)
                .orElseThrow(() -> new BusinessException(BusinessException.Reason.NOT_FOUND, "Coupon not found"));
        // 取得鎖後才讀時間，避免等待鎖時跨過到期界線。
        if (!coupon.markUsed(Instant.now())) {
            throw new BusinessException(BusinessException.Reason.CONFLICT, "Coupon is no longer usable");
        }
        return activities.faceValue(coupon.activityId());
    }
}

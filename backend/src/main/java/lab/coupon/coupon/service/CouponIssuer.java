package lab.coupon.coupon.service;

import java.time.Instant;
import java.util.Optional;
import lab.coupon.activity.service.ActivityInventoryService;
import lab.coupon.coupon.dto.ClaimEvent;
import lab.coupon.coupon.entity.IssuedCoupon;
import lab.coupon.coupon.repository.IssuedCouponRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponIssuer {
    private final ActivityInventoryService activities;
    private final IssuedCouponRepository coupons;

    CouponIssuer(ActivityInventoryService activities, IssuedCouponRepository coupons) {
        this.activities = activities;
        this.coupons = coupons;
    }

    @Transactional
    public boolean issue(ClaimEvent event) {
        // 同一活動的發券交易共用列鎖。重複投遞會在扣減前看到已提交的領券紀錄。
        ActivityInventoryService.LockedStock activity = activities.lockForIssue(event.activityId());
        Optional<IssuedCoupon> existing = coupons.findByActivityIdAndAccountId(event.activityId(), event.accountId());
        if (existing.isPresent()) {
            if (!existing.get().streamEventId().equals(event.streamEventId())) {
                throw new IllegalStateException("Different claim event already issued for account");
            }
            return false;
        }

        // 事件在預扣時已取得資格，延遲送達仍可發券。此處只更新 PostgreSQL，不再扣 Redis。
        activity.confirmIssue();
        coupons.save(new IssuedCoupon(event.activityId(), event.accountId(), event.streamEventId(), Instant.now()));
        return true;
    }
}

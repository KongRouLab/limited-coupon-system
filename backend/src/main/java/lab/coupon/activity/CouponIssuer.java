package lab.coupon.activity;

import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CouponIssuer {
    private final ActivityRepository activities;
    private final IssuedCouponRepository coupons;

    CouponIssuer(ActivityRepository activities, IssuedCouponRepository coupons) {
        this.activities = activities;
        this.coupons = coupons;
    }

    @Transactional
    public void issue(ClaimEvent event) {
        // 同一活動的發券交易共用列鎖。重複投遞會在扣減前看到已提交的領券紀錄。
        CouponActivity activity = activities.findLockedById(event.activityId()).orElseThrow();
        Optional<IssuedCoupon> existing = coupons.findByActivityIdAndAccountId(event.activityId(), event.accountId());
        if (existing.isPresent()) {
            if (!existing.get().streamEventId().equals(event.streamEventId())) {
                throw new IllegalStateException("Different claim event already issued for account");
            }
            return;
        }

        // 事件在預扣時已取得資格，延遲送達仍可發券。此處只更新 PostgreSQL，不再扣 Redis。
        activity.confirmIssue();
        coupons.save(new IssuedCoupon(event.activityId(), event.accountId(), event.streamEventId(), Instant.now()));
    }
}

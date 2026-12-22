package lab.coupon.activity;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class StockLifecycle {
    private final ActivityRepository activities;
    private final ActivityStock stock;

    StockLifecycle(ActivityRepository activities, ActivityStock stock) {
        this.activities = activities;
        this.stock = stock;
    }

    @Transactional
    public CouponActivity initialize(UUID id) {
        var activity = activities.findLockedById(id).orElseThrow();
        if (activity.state() != CouponActivity.StockState.NEW) return activity;
        // Only untouched stock may be initialized. Never refill an existing Redis key.
        if (activity.remaining() != activity.total() || !stock.initializeOnce(id, activity.total())) {
            activity.pause();
        } else {
            activity.markReady();
        }
        return activity;
    }

    @Transactional
    public void pause(UUID id, long observedVersion) {
        var activity = activities.findLockedById(id).orElseThrow();
        if (activity.state() == CouponActivity.StockState.READY && activity.version() == observedVersion) {
            activity.pause();
        }
    }
}

package lab.coupon.activity.service;

import lab.coupon.observability.TransactionLog;
import org.slf4j.event.Level;
import java.util.UUID;
import lab.coupon.activity.entity.CouponActivity;
import lab.coupon.activity.redis.ActivityStock;
import lab.coupon.activity.repository.ActivityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockLifecycle {
    private final ActivityRepository activities;
    private final ActivityStock stock;

    StockLifecycle(ActivityRepository activities, ActivityStock stock) {
        this.activities = activities;
        this.stock = stock;
    }

    @Transactional
    public CouponActivity initialize(UUID id) {
        CouponActivity activity = activities.findLockedById(id).orElseThrow();
        // 第二個請求取得列鎖後，須重新確認第一個請求是否已完成初始化。
        if (!activity.published() || activity.state() != CouponActivity.StockState.NEW) {
            TransactionLog.track("stock.skip", "activity.id", id, Level.DEBUG);
            return activity;
        }
        // 只有資料庫剩餘量等於總量，且 Redis 尚無庫存鍵時，才可首次寫入。
        // 如果任一條件不符，保留既有庫存並暫停活動，等待對帳。
        if (activity.remaining() != activity.total() || !stock.initializeOnce(id, activity.total())) {
            activity.pause();
            TransactionLog.track("stock.pause", "activity.id", id, Level.WARN);
        } else {
            activity.markReady();
            TransactionLog.track("stock.ready", "activity.id", id, Level.INFO);
        }
        return activity;
    }

    @Transactional
    public void pause(UUID id, long observedVersion) {
        CouponActivity activity = activities.findLockedById(id).orElseThrow();
        // 版本相符時才暫停，避免用舊的觀察結果覆蓋較新的狀態。
        if (activity.state() == CouponActivity.StockState.READY && activity.version() == observedVersion) {
            activity.pause();
            TransactionLog.track("stock.pause", "activity.id", id, Level.WARN);
        }
    }
}

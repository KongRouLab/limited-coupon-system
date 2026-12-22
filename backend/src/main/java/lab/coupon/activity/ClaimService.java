package lab.coupon.activity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class ClaimService {
    record Result(HttpStatus status, String code, String eventId, long retryAfterSeconds) {}

    private final ActivityRepository activities;
    private final StockLifecycle lifecycle;
    private final ClaimStock stock;
    private final int limit;
    private final long windowMs;

    ClaimService(ActivityRepository activities, StockLifecycle lifecycle, ClaimStock stock,
                 @Value("${coupon.claim.rate.limit:5}") int limit,
                 @Value("${coupon.claim.rate.window-ms:10000}") long windowMs) {
        if (limit <= 0 || windowMs <= 0) throw new IllegalArgumentException("Claim rate must be positive");
        this.activities = activities;
        this.lifecycle = lifecycle;
        this.stock = stock;
        this.limit = limit;
        this.windowMs = windowMs;
    }

    Result claim(ClaimRequest request) {
        try {
            // 先在 Redis 限流，讓被拒絕的請求不必查 PostgreSQL。
            long retryMs = stock.retryAfterMillis(request, limit, windowMs);
            if (retryMs > 0) {
                return new Result(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", null, Math.ceilDiv(retryMs, 1000));
            }
            CouponActivity activity = activities.findById(request.activityId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            if (activity.state() == CouponActivity.StockState.NEW && activity.period(java.time.Instant.now())
                    == CouponActivity.Period.ACTIVE) {
                activity = lifecycle.initialize(request.activityId());
            }
            String outcome = stock.reserve(request, activity);
            // 確認庫存或事件資料異常才暫停活動，Redis 連線失敗則由下方回傳 503。
            if ("INVALID_STOCK".equals(outcome)) {
                lifecycle.pause(activity.id(), activity.version());
                outcome = "UNAVAILABLE";
            }
            return response(outcome);
        } catch (DataAccessException failure) {
            return response("UNAVAILABLE");
        }
    }

    static Result response(String outcome) {
        if (outcome != null && outcome.startsWith("QUEUED:")) {
            return new Result(HttpStatus.ACCEPTED, "QUEUED", outcome.substring("QUEUED:".length()), 0);
        }
        if ("UNAVAILABLE".equals(outcome) || outcome == null) {
            return new Result(HttpStatus.SERVICE_UNAVAILABLE, "STOCK_UNAVAILABLE", null, 0);
        }
        return new Result(HttpStatus.CONFLICT, outcome, null, 0);
    }
}

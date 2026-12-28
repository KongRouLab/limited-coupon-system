package lab.coupon.claim.service;

import lab.coupon.activity.dto.ClaimWindow;
import lab.coupon.activity.service.ActivityService;
import lab.coupon.activity.service.StockLifecycle;
import lab.coupon.auth.service.AccountService;
import lab.coupon.claim.dto.ClaimRequest;
import lab.coupon.claim.redis.ClaimStock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class ClaimService {
    public enum Outcome { RATE_LIMITED, QUEUED, UNAVAILABLE, REJECTED }

    public record Result(Outcome status, String code, String eventId, long retryAfterSeconds) {}

    private final ActivityService activities;
    private final StockLifecycle lifecycle;
    private final ClaimStock stock;
    private final AccountService accounts;
    private final int limit;
    private final long windowMs;

    ClaimService(ActivityService activities, StockLifecycle lifecycle, ClaimStock stock, AccountService accounts,
                 @Value("${coupon.claim.rate.limit:5}") int limit,
                 @Value("${coupon.claim.rate.window-ms:10000}") long windowMs) {
        if (limit <= 0 || windowMs <= 0) {
            throw new IllegalArgumentException("Claim rate must be positive");
        }
        this.activities = activities;
        this.lifecycle = lifecycle;
        this.stock = stock;
        this.accounts = accounts;
        this.limit = limit;
        this.windowMs = windowMs;
    }

    public Result claim(ClaimRequest request) {
        try {
            // 先在 Redis 限流，讓被拒絕的請求不必查 PostgreSQL。
            long retryMs = stock.retryAfterMillis(request, limit, windowMs);
            if (retryMs > 0) {
                return new Result(Outcome.RATE_LIMITED, "RATE_LIMITED", null, Math.ceilDiv(retryMs, 1000));
            }
            accounts.requireMember(request.accountId());
            ClaimWindow activity = activities.forClaim(request.activityId());
            String outcome = stock.reserve(request, activity);
            // 確認庫存或事件資料異常才暫停活動，Redis 連線失敗則由下方回傳 503。
            if ("INVALID_STOCK".equals(outcome)) {
                lifecycle.pause(activity.id(), activity.version());
                outcome = "UNAVAILABLE";
            }
            return response(outcome);
        } catch (DataAccessException failure) {
            org.slf4j.LoggerFactory.getLogger(ClaimService.class).atError()
                    .addKeyValue("activity.id", request.activityId())
                    .addKeyValue("error.type", failure.getClass().getName()).log("Claim storage failed");
            return response("UNAVAILABLE");
        }
    }

    static Result response(String outcome) {
        if (outcome != null && outcome.startsWith("QUEUED:")) {
            return new Result(Outcome.QUEUED, "QUEUED", outcome.substring("QUEUED:".length()), 0);
        }
        if ("UNAVAILABLE".equals(outcome) || outcome == null) {
            return new Result(Outcome.UNAVAILABLE, "STOCK_UNAVAILABLE", null, 0);
        }
        return new Result(Outcome.REJECTED, outcome, null, 0);
    }
}

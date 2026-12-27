package lab.coupon.activity.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import lab.coupon.activity.dto.ActivityView;
import lab.coupon.activity.dto.ClaimWindow;
import lab.coupon.activity.entity.CouponActivity;
import lab.coupon.activity.redis.ActivityStock;
import lab.coupon.activity.repository.ActivityRepository;
import lab.coupon.common.exception.BusinessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class ActivityService {
    private final ActivityRepository activities;
    private final ActivityStock stock;
    private final StockLifecycle lifecycle;

    public ActivityService(ActivityRepository activities, ActivityStock stock, StockLifecycle lifecycle) {
        this.activities = activities;
        this.stock = stock;
        this.lifecycle = lifecycle;
    }

    public List<ActivityView> list(int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 20) {
            throw new BusinessException(BusinessException.Reason.INVALID_INPUT);
        }
        PageRequest request = PageRequest.of(page, 20, Sort.by("startsAt", "id"));
        return views(activities.findByPublishedTrue(request));
    }

    public ActivityView detail(UUID id) {
        CouponActivity activity = findPublished(id);
        return views(List.of(activity)).getFirst();
    }

    public ClaimWindow forClaim(UUID id) {
        CouponActivity activity = findPublished(id);
        if (activity.state() == CouponActivity.StockState.NEW
                && activity.period(Instant.now()) == CouponActivity.Period.ACTIVE) {
            activity = lifecycle.initialize(id);
        }
        return ClaimWindow.from(activity);
    }

    private CouponActivity findPublished(UUID id) {
        return activities.findById(id)
                .filter(CouponActivity::published)
                .orElseThrow(() -> new BusinessException(BusinessException.Reason.NOT_FOUND));
    }

    private List<ActivityView> views(List<CouponActivity> rows) {
        List<CouponActivity> initialized = rows.stream()
                .map(row -> row.state() == CouponActivity.StockState.NEW ? lifecycle.initialize(row.id()) : row)
                .toList();
        List<String> values = stock.read(initialized.stream().map(CouponActivity::id).toList());
        Instant now = Instant.now();
        List<ActivityView> result = new ArrayList<ActivityView>();
        for (int i = 0; i < initialized.size(); i++) {
            CouponActivity activity = initialized.get(i);
            // null 表示庫存未知，0 表示庫存已知且售罄。
            Integer remaining = null;
            if (activity.state() == CouponActivity.StockState.READY) {
                OptionalInt count = ActivityStock.parseRemaining(values.get(i), activity.total());
                if (count.isPresent()) {
                    remaining = count.getAsInt();
                } else {
                    lifecycle.pause(activity.id(), activity.version());
                }
            }
            result.add(activity.view(now, remaining));
        }
        return result;
    }
}

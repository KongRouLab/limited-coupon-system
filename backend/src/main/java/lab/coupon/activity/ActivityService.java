package lab.coupon.activity;

import java.util.OptionalInt;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
record ActivityService(ActivityRepository activities, ActivityStock stock, StockLifecycle lifecycle) {
    List<CouponActivity.View> list(int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        PageRequest request = PageRequest.of(page, 20, Sort.by("startsAt", "id"));
        return views(activities.findAll(request).getContent());
    }

    CouponActivity.View detail(UUID id) {
        CouponActivity activity = activities.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return views(List.of(activity)).getFirst();
    }

    private List<CouponActivity.View> views(List<CouponActivity> rows) {
        List<CouponActivity> initialized = rows.stream().map(row -> row.state() == CouponActivity.StockState.NEW
                ? lifecycle.initialize(row.id()) : row).toList();
        List<String> values = stock.read(initialized.stream().map(CouponActivity::id).toList());
        Instant now = Instant.now();
        List<CouponActivity.View> result = new ArrayList<CouponActivity.View>();
        for (int i = 0; i < initialized.size(); i++) {
            CouponActivity activity = initialized.get(i);
            // null 表示庫存未知，0 表示庫存已知且售罄。
            Integer remaining = null;
            if (activity.state() == CouponActivity.StockState.READY) {
                OptionalInt count = ActivityStock.parseRemaining(values.get(i), activity.total());
                if (count.isPresent()) remaining = count.getAsInt();
                else lifecycle.pause(activity.id(), activity.version());
            }
            result.add(activity.view(now, remaining));
        }
        return result;
    }
}

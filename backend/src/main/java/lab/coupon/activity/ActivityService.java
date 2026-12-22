package lab.coupon.activity;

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
        var request = PageRequest.of(page, 20, Sort.by("startsAt", "id"));
        return views(activities.findAll(request).getContent());
    }

    CouponActivity.View detail(UUID id) {
        var activity = activities.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return views(List.of(activity)).getFirst();
    }

    private List<CouponActivity.View> views(List<CouponActivity> rows) {
        var initialized = rows.stream().map(row -> row.state() == CouponActivity.StockState.NEW
                ? lifecycle.initialize(row.id()) : row).toList();
        var values = stock.read(initialized.stream().map(CouponActivity::id).toList());
        Instant now = Instant.now();
        var result = new ArrayList<CouponActivity.View>();
        for (int i = 0; i < initialized.size(); i++) {
            var activity = initialized.get(i);
            Integer remaining = null;
            if (activity.state() == CouponActivity.StockState.READY) {
                var count = ActivityStock.parseRemaining(values.get(i), activity.total());
                if (count.isPresent()) remaining = count.getAsInt();
                else lifecycle.pause(activity.id(), activity.version());
            }
            result.add(activity.view(now, remaining));
        }
        return result;
    }
}

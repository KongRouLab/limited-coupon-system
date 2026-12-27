package lab.coupon.activity.service;

import java.time.Instant;
import java.util.*;
import lab.coupon.activity.dto.AdminActivityRow;
import lab.coupon.activity.entity.CouponActivity;
import lab.coupon.activity.redis.ActivityStock;
import lab.coupon.activity.repository.ActivityRepository;
import lab.coupon.admin.dto.AdminPage;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class AdminActivityQueryService {
    private final ActivityRepository activities;
    private final ActivityStock stock;

    public AdminActivityQueryService(ActivityRepository activities, ActivityStock stock) {
        this.activities = activities;
        this.stock = stock;
    }

    public AdminPage<AdminActivityRow> list(int page) {
        Slice<CouponActivity> rows = activities.findAll(AdminPage.request(page, Sort.by("startsAt", "id").descending()));
        Instant databaseAt = Instant.now();
        List<String> values = stock.read(rows.stream().map(CouponActivity::id).toList());
        Instant redisAt = Instant.now();
        List<AdminActivityRow> result = new ArrayList<>();
        for (int i = 0; i < rows.getNumberOfElements(); i++) {
            CouponActivity activity = rows.getContent().get(i);
            OptionalInt count = ActivityStock.parseRemaining(values.get(i), activity.total());
            Integer remaining = activity.state() == CouponActivity.StockState.READY && count.isPresent()
                    ? count.getAsInt() : null;
            result.add(new AdminActivityRow(
                    activity.id(),
                    activity.title(),
                    activity.total(),
                    activity.faceValueTwd(),
                    activity.startsAt(),
                    activity.endsAt(),
                    activity.published(),
                    activity.version(),
                    activity.total() - activity.remaining(), // PostgreSQL 已發券數
                    remaining, // Redis 預扣後的剩餘量
                    databaseAt,
                    redisAt
            ));
        }
        return new AdminPage<>(result, page, rows.hasNext());
    }
}

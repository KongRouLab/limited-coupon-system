package lab.coupon.activity.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lab.coupon.activity.dto.ActivityView;

@Entity
@Table(schema = "coupon", name = "coupon_activity")
public class CouponActivity {
    public enum StockState { NEW, READY, PAUSED }
    public enum Period { UPCOMING, ACTIVE, ENDED }

    @Id private UUID id;
    @Version private long version;
    @Column(nullable = false, length = 120) private String title;
    private boolean published = true;
    private int total;
    private int remaining;
    private Instant startsAt;
    private Instant endsAt;
    private int faceValueTwd;
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private StockState stockState;

    protected CouponActivity() {}

    public CouponActivity(UUID id, String title, int total, Instant start, Instant end, int faceValueTwd) {
        if (total <= 0 || faceValueTwd <= 0 || !start.isBefore(end) || title.isBlank()) {
            throw new IllegalArgumentException("Invalid activity");
        }
        this.id = id;
        this.title = title;
        this.total = total;
        this.remaining = total;
        this.startsAt = start;
        this.endsAt = end;
        this.faceValueTwd = faceValueTwd;
        this.stockState = StockState.NEW;
    }

    // 活動區間包含開始時間，並排除結束時間。因此到達 endsAt 時立即回傳 ENDED。
    public Period period(Instant now) {
        if (now.isBefore(startsAt)) {
            return Period.UPCOMING;
        }
        return now.isBefore(endsAt) ? Period.ACTIVE : Period.ENDED;
    }

    public boolean published() { return published; }
    public void publish() { published = true; }
    public String title() { return title; }

    public static CouponActivity draft(String title, int total, Instant start, Instant end, int value) {
        CouponActivity activity = new CouponActivity(UUID.randomUUID(), title, total, start, end, value);
        activity.published = false;
        return activity;
    }

    public void revise(CouponActivity draft) {
        if (published) {
            throw new IllegalStateException("Published activity");
        }
        title = draft.title;
        total = draft.total;
        remaining = total;
        startsAt = draft.startsAt;
        endsAt = draft.endsAt;
        faceValueTwd = draft.faceValueTwd;
    }

    public UUID id() { return id; }
    public long version() { return version; }
    public Instant startsAt() { return startsAt; }
    public Instant endsAt() { return endsAt; }
    public int total() { return total; }
    public int faceValueTwd() { return faceValueTwd; }
    public int remaining() { return remaining; }
    public StockState state() { return stockState; }
    public void confirmIssue() {
        if (remaining <= 0) {
            throw new IllegalStateException("No remaining database stock");
        }
        remaining--;
    }
    public void pause() { stockState = StockState.PAUSED; }
    public void markReady() {
        if (stockState != StockState.NEW) {
            throw new IllegalStateException("Reconciliation required");
        }
        stockState = StockState.READY;
    }

    public ActivityView view(Instant now, Integer stock) {
        return new ActivityView(
                id,
                title,
                total,
                faceValueTwd,
                startsAt,
                endsAt,
                period(now),
                stock,
                stock != null
        );
    }
}

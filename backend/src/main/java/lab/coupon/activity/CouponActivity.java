package lab.coupon.activity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "coupon", name = "coupon_activity")
public class CouponActivity {
    enum StockState { NEW, READY, PAUSED }
    enum Period { UPCOMING, ACTIVE, ENDED }

    @Id private UUID id;
    @Version private long version;
    @Column(nullable = false, length = 120) private String title;
    private int total;
    private int remaining;
    private Instant startsAt;
    private Instant endsAt;
    private int faceValueTwd;
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private StockState stockState;

    protected CouponActivity() {}

    CouponActivity(UUID id, String title, int total, Instant start, Instant end, int faceValueTwd) {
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
    Period period(Instant now) {
        if (now.isBefore(startsAt)) return Period.UPCOMING;
        return now.isBefore(endsAt) ? Period.ACTIVE : Period.ENDED;
    }

    UUID id() { return id; }
    long version() { return version; }
    Instant startsAt() { return startsAt; }
    Instant endsAt() { return endsAt; }
    int total() { return total; }
    int faceValueTwd() { return faceValueTwd; }
    int remaining() { return remaining; }
    StockState state() { return stockState; }
    void confirmIssue() {
        if (remaining <= 0) throw new IllegalStateException("No remaining database stock");
        remaining--;
    }
    void pause() { stockState = StockState.PAUSED; }
    void markReady() {
        if (stockState != StockState.NEW) throw new IllegalStateException("Reconciliation required");
        stockState = StockState.READY;
    }

    record View(UUID id, String title, int total, int faceValueTwd, Instant startsAt,
                Instant endsAt, Period period, Integer remaining, boolean stockKnown) {}

    View view(Instant now, Integer stock) {
        return new View(id, title, total, faceValueTwd, startsAt, endsAt, period(now), stock, stock != null);
    }
}

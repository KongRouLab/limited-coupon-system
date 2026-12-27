package lab.coupon.coupon.entity;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "coupon", name = "issued_coupon")
public class IssuedCoupon {
    private static final Duration VALIDITY = Duration.ofDays(7);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "activity_id", nullable = false, updatable = false)
    private UUID activityId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "stream_event_id", nullable = false, length = 64, updatable = false)
    private String streamEventId;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CouponStatus status = CouponStatus.UNUSED;

    protected IssuedCoupon() {}

    public IssuedCoupon(UUID activityId, UUID accountId, String streamEventId, Instant issuedAt) {
        this.activityId = activityId;
        this.accountId = accountId;
        this.streamEventId = streamEventId;
        this.issuedAt = issuedAt;
        this.expiresAt = issuedAt.plus(VALIDITY);
    }

    public UUID activityId() { return activityId; }

    public boolean markUsed(Instant now) {
        if (status.effectiveAt(expiresAt, now) != CouponStatus.UNUSED) {
            return false;
        }
        status = CouponStatus.USED;
        return true;
    }

    public Instant expiresAt() { return expiresAt; }
    public String streamEventId() { return streamEventId; }
}

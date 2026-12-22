package lab.coupon.activity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "coupon", name = "issued_coupon")
class IssuedCoupon {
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

    protected IssuedCoupon() {}

    IssuedCoupon(UUID activityId, UUID accountId, String streamEventId, Instant issuedAt) {
        this.activityId = activityId;
        this.accountId = accountId;
        this.streamEventId = streamEventId;
        this.issuedAt = issuedAt;
    }

    String streamEventId() { return streamEventId; }
}

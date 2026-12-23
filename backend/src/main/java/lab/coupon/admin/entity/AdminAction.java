package lab.coupon.admin.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lab.coupon.admin.dto.AdminActionView;

@Entity
@Table(schema = "coupon", name = "admin_action")
public class AdminAction {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    private UUID actor;
    @Column(length = 40) private String action;
    @Column(length = 40) private String target;
    private Instant occurredAt;

    protected AdminAction() {}

    public AdminAction(UUID actor, String action, String target) {
        this.actor = actor;
        this.action = action;
        this.target = target;
        occurredAt = Instant.now();
    }

    public AdminActionView view() { return new AdminActionView(id, actor, action, target, occurredAt); }
}

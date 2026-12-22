package lab.coupon.checkout;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(schema = "coupon", name = "purchase_order")
class PurchaseOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID accountId;
    private UUID couponId;
    private UUID requestId;
    private long subtotalTwd;
    private long discountTwd;
    private Instant createdAt;

    @Embeddable
    record Line(String sku, String productName, int unitPriceTwd, int quantity) {
        long subtotal() { return (long) unitPriceTwd * quantity; }
    }

    @ElementCollection
    @CollectionTable(schema = "coupon", name = "purchase_order_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderBy("sku ASC")
    private List<Line> lines = new ArrayList<>();

    protected PurchaseOrder() {}

    PurchaseOrder(UUID accountId, UUID couponId, UUID requestId, List<Line> lines, int couponValue, Instant now) {
        this.accountId = accountId;
        this.couponId = couponId;
        this.requestId = requestId;
        this.lines.addAll(lines);
        this.subtotalTwd = lines.stream().mapToLong(Line::subtotal).sum();
        this.discountTwd = Math.min(subtotalTwd, couponValue);
        this.createdAt = now.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    boolean matches(UUID requestedCoupon, Map<String, Integer> quantities) {
        return Objects.equals(couponId, requestedCoupon) && lines.size() == quantities.size()
                && lines.stream().allMatch(line -> Objects.equals(quantities.get(line.sku()), line.quantity()));
    }

    record View(UUID id, UUID couponId, List<Line> items, long subtotalTwd, long discountTwd,
                long totalTwd, Instant createdAt) {}

    View view() {
        return new View(id, couponId, List.copyOf(lines), subtotalTwd, discountTwd,
                subtotalTwd - discountTwd, createdAt);
    }
}

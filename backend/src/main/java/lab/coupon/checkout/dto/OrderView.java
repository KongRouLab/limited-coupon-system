package lab.coupon.checkout.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderView(
        UUID id,
        UUID couponId,
        List<Item> items,
        long subtotalTwd,
        long discountTwd,
        long totalTwd,
        Instant createdAt
) {
    public record Item(String sku, String productName, int unitPriceTwd, int quantity) {}
}

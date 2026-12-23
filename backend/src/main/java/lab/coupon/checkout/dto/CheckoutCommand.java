package lab.coupon.checkout.dto;

import java.util.List;
import java.util.UUID;

public record CheckoutCommand(List<Item> items, UUID couponId) {
    public record Item(String sku, int quantity, Integer expectedUnitPriceTwd) {}
}

package lab.coupon.checkout.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lab.coupon.checkout.dto.CheckoutCommand;
import lab.coupon.checkout.dto.OrderView;
import lab.coupon.checkout.entity.PurchaseOrder;
import lab.coupon.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CheckoutTest {
    private final UUID account = UUID.randomUUID();
    private final UUID coupon = UUID.randomUUID();
    private final UUID request = UUID.randomUUID();
    private final List<PurchaseOrder.Line> lines = List.of(new PurchaseOrder.Line("tea", "紅茶", 80, 2));

    @Test void maximumDiscountIsTheSubtotal() {
        OrderView view = new PurchaseOrder(account, coupon, request, lines, 200, Instant.EPOCH).view();
        assertEquals(160, view.subtotalTwd());
        assertEquals(160, view.discountTwd());
        assertEquals(0, view.totalTwd());
    }

    @Test void smallerDiscountAndNoCouponUseServerUnitPrices() {
        assertEquals(110, new PurchaseOrder(account, coupon, request, lines, 50, Instant.EPOCH).view().totalTwd());
        assertEquals(160, new PurchaseOrder(account, null, request, lines, 0, Instant.EPOCH).view().totalTwd());
    }

    @Test void retryMustMatchCouponAndQuantities() {
        PurchaseOrder order = new PurchaseOrder(account, coupon, request, lines, 50, Instant.EPOCH);
        assertTrue(order.matches(coupon, Map.of("tea", 2)));
        assertFalse(order.matches(coupon, Map.of("tea", 1)));
        assertFalse(order.matches(null, Map.of("tea", 2)));
    }

    @Test void repeatedSkuIsRejected() {
        assertThrows(BusinessException.class, () -> CheckoutService.quantities(List.of(
                new CheckoutCommand.Item("tea", 1, null), new CheckoutCommand.Item("tea", 2, null))));
    }
}

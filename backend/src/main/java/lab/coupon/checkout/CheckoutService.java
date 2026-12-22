package lab.coupon.checkout;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import lab.coupon.activity.CouponRedemption;
import lab.coupon.auth.AccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class CheckoutService {
    private final AccountRepository accounts;
    private final ProductRepository products;
    private final PurchaseOrderRepository orders;
    private final CouponRedemption redemption;

    CheckoutService(AccountRepository accounts, ProductRepository products,
                    PurchaseOrderRepository orders, CouponRedemption redemption) {
        this.accounts = accounts;
        this.products = products;
        this.orders = orders;
        this.redemption = redemption;
    }

    record Result(PurchaseOrder.View order, boolean created) {}

    @Transactional
    public Result checkout(UUID account, UUID requestId, CheckoutController.Request request) {
        Map<String, Integer> quantities = quantities(request.items());
        // 同帳號的重送先取得帳號列鎖，再檢查已提交的訂單。
        accounts.findLockedById(account).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Optional<PurchaseOrder> existing = orders.findByAccountIdAndRequestId(account, requestId);
        if (existing.isPresent()) {
            PurchaseOrder order = existing.get();
            if (!order.matches(request.couponId(), quantities)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Request key reused with different checkout");
            }
            return new Result(order.view(), false);
        }

        List<Product> found = products.findAllById(quantities.keySet());
        if (found.size() != quantities.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown product");
        }
        List<PurchaseOrder.Line> lines = found.stream()
                .sorted(java.util.Comparator.comparing(Product::sku))
                .map(product -> new PurchaseOrder.Line(product.sku(), product.name(),
                        product.unitPriceTwd(), quantities.get(product.sku()))).toList();

        int value = request.couponId() == null ? 0 : redemption.use(account, request.couponId());
        // 核銷與建單共用交易。寫入訂單或明細失敗時，券狀態也會回滾。
        PurchaseOrder order = new PurchaseOrder(account, request.couponId(), requestId, lines, value, Instant.now());
        return new Result(orders.saveAndFlush(order).view(), true);
    }

    static Map<String, Integer> quantities(List<CheckoutController.Item> items) {
        Map<String, Integer> result = new TreeMap<>();
        for (CheckoutController.Item item : items) {
            if (result.putIfAbsent(item.sku(), item.quantity()) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate product");
            }
        }
        return result;
    }
}

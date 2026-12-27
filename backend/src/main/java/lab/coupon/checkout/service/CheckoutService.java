package lab.coupon.checkout.service;

import lab.coupon.observability.TransactionLog;
import org.slf4j.event.Level;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import lab.coupon.auth.service.AccountService;
import lab.coupon.checkout.dto.CheckoutCommand;
import lab.coupon.checkout.dto.OrderView;
import lab.coupon.checkout.entity.PurchaseOrder;
import lab.coupon.checkout.repository.PurchaseOrderRepository;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.coupon.service.CouponRedemption;
import lab.coupon.product.service.ProductQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckoutService {
    private final AccountService accounts;
    private final ProductQueryService products;
    private final PurchaseOrderRepository orders;
    private final CouponRedemption redemption;

    CheckoutService(AccountService accounts, ProductQueryService products,
                    PurchaseOrderRepository orders, CouponRedemption redemption) {
        this.accounts = accounts;
        this.products = products;
        this.orders = orders;
        this.redemption = redemption;
    }

    public record Result(OrderView order, boolean created) {}

    @Transactional
    public Result checkout(UUID account, UUID requestId, CheckoutCommand request) {
        TransactionLog.track("checkout", "coupon.id", request.couponId(), Level.DEBUG);
        Map<String, Integer> quantities = quantities(request.items());
        // 同帳號的重送先取得帳號列鎖，再檢查已提交的訂單。
        if (!accounts.lockForCheckout(account)) {
            throw new BusinessException(BusinessException.Reason.UNAUTHENTICATED);
        }
        Optional<PurchaseOrder> existing = orders.findByAccountIdAndRequestId(account, requestId);
        if (existing.isPresent()) {
            PurchaseOrder order = existing.get();
            if (!order.matches(request.couponId(), quantities)) {
                throw new BusinessException(BusinessException.Reason.CONFLICT, "Request key reused with different checkout");
            }
            TransactionLog.track("checkout.replay", "order.id", order.view().id(), Level.DEBUG);
            return new Result(order.view(), false);
        }

        List<ProductQueryService.Snapshot> found = products.lockForCheckout(quantities.keySet());
        if (found.size() != quantities.size()) {
            throw new BusinessException(BusinessException.Reason.INVALID_INPUT, "Unknown product");
        }
        for (ProductQueryService.Snapshot product : found) {
            CheckoutCommand.Item item = request.items().stream()
                    .filter(entry -> product.sku().equals(entry.sku())).findFirst().orElseThrow();
            if (!product.listed() || (item.expectedUnitPriceTwd() != null
                    && item.expectedUnitPriceTwd() != product.unitPriceTwd())) {
                throw new BusinessException(BusinessException.Reason.CATALOG_CHANGED);
            }
        }
        List<PurchaseOrder.Line> lines = found.stream()
                .map(product -> new PurchaseOrder.Line(product.sku(), product.name(),
                        product.unitPriceTwd(), quantities.get(product.sku()))).toList();

        int value = request.couponId() == null ? 0 : redemption.use(account, request.couponId());
        // 核銷與建單共用交易。寫入訂單或明細失敗時，券狀態也會回滾。
        PurchaseOrder order = new PurchaseOrder(account, request.couponId(), requestId, lines, value, Instant.now());
        OrderView saved = orders.saveAndFlush(order).view();
        TransactionLog.track("checkout.created", "order.id", saved.id(), Level.INFO);
        return new Result(saved, true);
    }

    static Map<String, Integer> quantities(List<CheckoutCommand.Item> items) {
        Map<String, Integer> result = new TreeMap<>();
        for (CheckoutCommand.Item item : items) {
            if (result.putIfAbsent(item.sku(), item.quantity()) != null) {
                throw new BusinessException(BusinessException.Reason.INVALID_INPUT, "Duplicate product");
            }
        }
        return result;
    }
}

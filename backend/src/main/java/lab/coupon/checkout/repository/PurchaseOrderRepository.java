package lab.coupon.checkout.repository;

import java.util.Optional;
import java.util.UUID;
import lab.coupon.checkout.entity.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {
    Optional<PurchaseOrder> findByAccountIdAndRequestId(UUID accountId, UUID requestId);
}

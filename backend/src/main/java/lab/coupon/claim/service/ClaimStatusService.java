package lab.coupon.claim.service;

import java.util.Optional;
import java.util.UUID;
import lab.coupon.claim.dto.ClaimResponse;
import lab.coupon.claim.redis.ClaimReceiptStore;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.coupon.service.CouponQueryService;
import org.springframework.stereotype.Service;

@Service
public class ClaimStatusService {
    private final CouponQueryService coupons;
    private final ClaimReceiptStore receipts;

    public ClaimStatusService(CouponQueryService coupons, ClaimReceiptStore receipts) {
        this.coupons = coupons;
        this.receipts = receipts;
    }

    public ClaimResponse status(UUID activity, UUID account) {
        Optional<String> issued = coupons.issuedEvent(activity, account);
        if (issued.isPresent()) {
            return new ClaimResponse("ISSUED", issued.get());
        }

        // 只有預扣紀錄與事件都存在，才能確認請求已受理。
        String event = receipts.pendingEvent(activity, account)
                .orElseThrow(() -> new BusinessException(BusinessException.Reason.NOT_FOUND));
        return new ClaimResponse("QUEUED", event);
    }
}

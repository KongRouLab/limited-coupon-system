package lab.coupon.coupon.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lab.coupon.coupon.dto.CouponSummary;
import lab.coupon.coupon.entity.CouponStatus;
import lab.coupon.coupon.entity.IssuedCoupon;
import lab.coupon.coupon.repository.IssuedCouponRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;

@Service
public class CouponQueryService {
    private final IssuedCouponRepository coupons;

    public CouponQueryService(IssuedCouponRepository coupons) {
        this.coupons = coupons;
    }

    public Optional<String> issuedEvent(UUID activity, UUID account) {
        return coupons.findByActivityIdAndAccountId(activity, account).map(IssuedCoupon::streamEventId);
    }

    public static final int PAGE_SIZE = 20;

    public record Item(UUID id, UUID activityId, String title, int faceValueTwd,
                Instant issuedAt, Instant expiresAt, CouponStatus status) {}
    public record Result(List<Item> items, int page, boolean hasNext) {}

    public Result list(UUID account, int page) {
        Slice<CouponSummary> slice = coupons.findOwned(account, PageRequest.of(page, PAGE_SIZE));
        Instant now = Instant.now();
        List<Item> items = slice.getContent().stream().map(row -> new Item(row.id(), row.activityId(),
                row.title(), row.faceValueTwd(), row.issuedAt(), row.expiresAt(),
                row.status().effectiveAt(row.expiresAt(), now))).toList();
        return new Result(items, page, slice.hasNext());
    }
}

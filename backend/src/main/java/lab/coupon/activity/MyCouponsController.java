package lab.coupon.activity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/coupons/me")
record MyCouponsController(IssuedCouponRepository coupons) {
    private static final int PAGE_SIZE = 20;

    record Item(UUID id, UUID activityId, String title, int faceValueTwd,
                Instant issuedAt, Instant expiresAt, CouponStatus status) {}
    record Result(List<Item> items, int page, boolean hasNext) {}

    @GetMapping
    ResponseEntity<Result> list(@RequestParam(defaultValue = "0") int page,
                                @AuthenticationPrincipal Jwt jwt) {
        if (page < 0 || page > Integer.MAX_VALUE / PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        UUID account = ClaimRequest.accountFromSubject(jwt.getSubject());
        Slice<CouponSummary> slice = coupons.findOwned(account, PageRequest.of(page, PAGE_SIZE));
        Instant now = Instant.now();
        List<Item> items = slice.getContent().stream().map(row -> new Item(row.id(), row.activityId(),
                row.title(), row.faceValueTwd(), row.issuedAt(), row.expiresAt(),
                row.status().effectiveAt(row.expiresAt(), now))).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Result(items, page, slice.hasNext()));
    }
}

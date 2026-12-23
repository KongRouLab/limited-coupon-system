package lab.coupon.coupon.controller;

import java.util.UUID;
import lab.coupon.common.web.AccountSubject;
import lab.coupon.coupon.service.CouponQueryService;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/coupons/me")
record MyCouponsController(CouponQueryService coupons) {
    @GetMapping
    ResponseEntity<CouponQueryService.Result> list(@RequestParam(defaultValue = "0") int page,
                                @AuthenticationPrincipal Jwt jwt) {
        if (page < 0 || page > Integer.MAX_VALUE / CouponQueryService.PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        UUID account = AccountSubject.parse(jwt.getSubject());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(coupons.list(account, page));
    }
}

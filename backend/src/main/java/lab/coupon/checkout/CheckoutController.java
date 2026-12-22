package lab.coupon.checkout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
record CheckoutController(CheckoutService checkout) {
    record Item(@NotBlank @Size(max = 40) String sku, @Min(1) @Max(99) int quantity) {}
    record Request(@NotEmpty @Size(max = 50) List<@NotNull @Valid Item> items, UUID couponId) {}

    @PostMapping("/api/orders")
    ResponseEntity<PurchaseOrder.View> checkout(@RequestHeader("Idempotency-Key") UUID requestId,
                                                @Valid @RequestBody Request request,
                                                @AuthenticationPrincipal Jwt jwt) {
        UUID account;
        try {
            account = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException invalidSubject) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        CheckoutService.Result result = checkout.checkout(account, requestId, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore()).body(result.order());
    }
}

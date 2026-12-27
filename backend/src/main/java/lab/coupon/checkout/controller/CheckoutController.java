package lab.coupon.checkout.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;
import lab.coupon.checkout.dto.CheckoutCommand;
import lab.coupon.checkout.dto.OrderView;
import lab.coupon.checkout.service.CheckoutService;
import lab.coupon.common.web.AccountSubject;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
record CheckoutController(CheckoutService checkout) {
    record Item(@NotBlank @Size(max = 40) String sku, @Min(1) @Max(99) int quantity,
                @Positive Integer expectedUnitPriceTwd) {}
    record Request(@NotEmpty @Size(max = 50) List<@NotNull @Valid Item> items, UUID couponId) {}

    @PostMapping("/api/orders")
    ResponseEntity<OrderView> checkout(
            @RequestHeader("Idempotency-Key") UUID requestId,
            @Valid @RequestBody Request request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID account = AccountSubject.parse(jwt.getSubject());
        List<CheckoutCommand.Item> items = request.items().stream()
                .map(item -> new CheckoutCommand.Item(
                        item.sku(),
                        item.quantity(),
                        item.expectedUnitPriceTwd()
                ))
                .toList();
        CheckoutCommand command = new CheckoutCommand(items, request.couponId());
        CheckoutService.Result result = checkout.checkout(account, requestId, command);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore()).body(result.order());
    }
}

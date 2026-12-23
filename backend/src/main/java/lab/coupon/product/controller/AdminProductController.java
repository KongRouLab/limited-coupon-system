package lab.coupon.product.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import lab.coupon.admin.dto.AdminPage;
import lab.coupon.product.dto.AdminProductRow;
import lab.coupon.product.dto.CreateProduct;
import lab.coupon.product.dto.EditProduct;
import lab.coupon.product.service.AdminProductService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/products")
record AdminProductController(AdminProductService service) {

    @GetMapping
    AdminPage<AdminProductRow> list(@RequestParam(defaultValue = "0") int page,
                        @RequestParam(defaultValue = "") String q, @RequestParam(required = false) Boolean listed) {
        return service.list(page, q, listed);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void create(@Valid @RequestBody CreateProduct input, @AuthenticationPrincipal Jwt jwt) {
        service.create(input, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/{sku}")
    void edit(@PathVariable String sku, @Valid @RequestBody EditProduct input, @AuthenticationPrincipal Jwt jwt) {
        service.edit(sku, input, UUID.fromString(jwt.getSubject()));
    }
}

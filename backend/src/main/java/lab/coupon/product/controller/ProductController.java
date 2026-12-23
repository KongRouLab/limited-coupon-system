package lab.coupon.product.controller;

import lab.coupon.product.service.ProductQueryService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
record ProductController(ProductQueryService products) {
    @GetMapping
    ProductQueryService.Result list(@RequestParam(defaultValue = "0") int page) {
        return products.list(page);
    }
}

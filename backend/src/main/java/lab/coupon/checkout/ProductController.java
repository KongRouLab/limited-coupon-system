package lab.coupon.checkout;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/products")
record ProductController(ProductRepository products) {
    private static final int SIZE = 20;

    record Item(String sku, String name, int unitPriceTwd) {}
    record Result(List<Item> items, int page, boolean hasNext) {}

    @GetMapping
    Result list(@RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > Integer.MAX_VALUE / SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Slice<Product> slice = products.findAll(PageRequest.of(page, SIZE, Sort.by("sku")));
        List<Item> items = slice.getContent().stream()
                .map(product -> new Item(product.sku(), product.name(), product.unitPriceTwd())).toList();
        return new Result(items, page, slice.hasNext());
    }
}

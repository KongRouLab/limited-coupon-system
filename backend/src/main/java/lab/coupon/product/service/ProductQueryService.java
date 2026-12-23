package lab.coupon.product.service;

import java.util.List;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.product.entity.Product;
import lab.coupon.product.repository.ProductRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductQueryService {
    private final ProductRepository products;

    ProductQueryService(ProductRepository products) {
        this.products = products;
    }

    public record Snapshot(String sku, String name, int unitPriceTwd, boolean listed) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Snapshot> lockForCheckout(java.util.Collection<String> skus) {
        return products.findBySkuInOrderBySku(skus).stream()
                .map(p -> new Snapshot(p.sku(), p.name(), p.unitPriceTwd(), p.listed())).toList();
    }

    private static final int SIZE = 20;

    public record Item(String sku, String name, int unitPriceTwd) {}
    public record Result(List<Item> items, int page, boolean hasNext) {}

    public Result list(int page) {
        if (page < 0 || page > Integer.MAX_VALUE / SIZE) {
            throw new BusinessException(BusinessException.Reason.INVALID_INPUT);
        }
        Slice<Product> slice = products.search("", true, PageRequest.of(page, SIZE, Sort.by("sku")));
        List<Item> items = slice.getContent().stream()
                .map(product -> new Item(product.sku(), product.name(), product.unitPriceTwd())).toList();
        return new Result(items, page, slice.hasNext());
    }
}

package lab.coupon.product.service;

import java.util.List;
import java.util.UUID;
import lab.coupon.admin.dto.AdminPage;
import lab.coupon.admin.service.ActionService;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.product.dto.AdminProductRow;
import lab.coupon.product.dto.CreateProduct;
import lab.coupon.product.dto.EditProduct;
import lab.coupon.product.entity.Product;
import lab.coupon.product.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminProductService {
    private final ProductRepository products;
    private final ActionService actions;

    AdminProductService(ProductRepository products, ActionService actions) {
        this.products = products;
        this.actions = actions;
    }

    @Transactional(readOnly = true)
    public AdminPage<AdminProductRow> list(int page, String q, Boolean listed) {
        Slice<Product> rows = products.search(q.strip(), listed, AdminPage.request(page, Sort.by("sku")));
        List<AdminProductRow> items = rows.map(product -> new AdminProductRow(
                product.sku(),
                product.name(),
                product.unitPriceTwd(),
                product.listed(),
                product.version()
        )).getContent();
        return new AdminPage<>(items, page, rows.hasNext());
    }

    public void create(CreateProduct input, UUID actor) {
        Product product = new Product(input.sku(), input.name().strip(), input.unitPriceTwd());
        product.update(product.name(), product.unitPriceTwd(), false);
        try {
            products.saveAndFlush(product);
        } catch (DataIntegrityViolationException duplicate) {
            throw new BusinessException(BusinessException.Reason.CONFLICT, "Duplicate SKU", duplicate);
        }
        actions.record(actor, "CREATE_PRODUCT", product.sku());
    }

    public void edit(String sku, EditProduct input, UUID actor) {
        Product product = products.findById(sku).orElseThrow(() -> new BusinessException(BusinessException.Reason.NOT_FOUND));
        if (!product.version().equals(input.version())) {
            throw new BusinessException(BusinessException.Reason.CONFLICT);
        }
        product.update(input.name().strip(), input.unitPriceTwd(), input.listed());
        try {
            products.flush();
        } catch (OptimisticLockingFailureException stale) {
            throw new BusinessException(BusinessException.Reason.CONFLICT, "Product changed", stale);
        }
        actions.record(actor, "EDIT_PRODUCT", sku);
    }
}

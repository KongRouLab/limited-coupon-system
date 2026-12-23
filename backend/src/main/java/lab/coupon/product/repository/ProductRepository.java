package lab.coupon.product.repository;

import lab.coupon.product.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, String> {
    @org.springframework.data.jpa.repository.Query("""
            select p from Product p where (:listed is null or p.listed = :listed)
            and (:q = '' or locate(lower(:q), lower(p.name)) > 0 or locate(lower(:q), lower(p.sku)) > 0)
            """)
    org.springframework.data.domain.Slice<Product> search(String q, Boolean listed,
                                                         org.springframework.data.domain.Pageable page);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_READ)
    java.util.List<Product> findBySkuInOrderBySku(java.util.Collection<String> skus);
}

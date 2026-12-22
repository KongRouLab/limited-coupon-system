package lab.coupon.checkout;

import jakarta.persistence.*;

@Entity
@Table(schema = "coupon", name = "product")
class Product {
    @Id
    @Column(length = 40)
    private String sku;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "unit_price_twd", nullable = false)
    private int unitPriceTwd;

    protected Product() {}

    Product(String sku, String name, int unitPriceTwd) {
        this.sku = sku;
        this.name = name;
        this.unitPriceTwd = unitPriceTwd;
    }

    String sku() { return sku; }
    String name() { return name; }
    int unitPriceTwd() { return unitPriceTwd; }
}

package lab.coupon.product.entity;

import jakarta.persistence.*;

@Entity
@Table(schema = "coupon", name = "product")
public class Product {
    @Id
    @Column(length = 40)
    private String sku;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "unit_price_twd", nullable = false)
    private int unitPriceTwd;

    private boolean listed = true;
    @Version private Long version;

    public boolean listed() { return listed; }
    public Long version() { return version; }

    public void update(String name, int price, boolean listed) {
        this.name = name;
        this.unitPriceTwd = price;
        this.listed = listed;
    }

    protected Product() {}

    public Product(String sku, String name, int unitPriceTwd) {
        this.sku = sku;
        this.name = name;
        this.unitPriceTwd = unitPriceTwd;
    }

    public String sku() { return sku; }
    public String name() { return name; }
    public int unitPriceTwd() { return unitPriceTwd; }
}

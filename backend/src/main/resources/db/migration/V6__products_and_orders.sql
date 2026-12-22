CREATE TABLE coupon.product (
    sku varchar(40) PRIMARY KEY,
    name varchar(120) NOT NULL,
    unit_price_twd integer NOT NULL CHECK (unit_price_twd > 0)
);

INSERT INTO coupon.product (sku, name, unit_price_twd) VALUES
    ('notebook', '方格筆記本', 80),
    ('tea', '台灣紅茶', 160),
    ('mug', '陶瓷馬克杯', 320);

CREATE TABLE coupon.purchase_order (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES coupon.account(id),
    coupon_id uuid UNIQUE REFERENCES coupon.issued_coupon(id),
    request_id uuid NOT NULL,
    subtotal_twd bigint NOT NULL CHECK (subtotal_twd > 0),
    discount_twd bigint NOT NULL CHECK (discount_twd BETWEEN 0 AND subtotal_twd),
    created_at timestamptz NOT NULL,
    UNIQUE (account_id, request_id)
);

CREATE TABLE coupon.purchase_order_line (
    order_id uuid NOT NULL REFERENCES coupon.purchase_order(id) ON DELETE CASCADE,
    sku varchar(40) NOT NULL REFERENCES coupon.product(sku),
    product_name varchar(120) NOT NULL,
    unit_price_twd integer NOT NULL CHECK (unit_price_twd > 0),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (order_id, sku)
);

ALTER TABLE coupon.account ADD COLUMN role varchar(12) NOT NULL DEFAULT 'MEMBER'
    CHECK (role IN ('MEMBER','ADMIN'));
ALTER TABLE coupon.coupon_activity ADD COLUMN published boolean NOT NULL DEFAULT true;
ALTER TABLE coupon.product ADD COLUMN listed boolean NOT NULL DEFAULT true,
    ADD COLUMN version bigint NOT NULL DEFAULT 0;

CREATE TABLE coupon.admin_action (
    id uuid PRIMARY KEY,
    actor uuid NOT NULL REFERENCES coupon.account(id),
    action varchar(40) NOT NULL,
    target varchar(40) NOT NULL,
    occurred_at timestamptz NOT NULL
);
CREATE INDEX admin_action_time ON coupon.admin_action (occurred_at DESC, id DESC);

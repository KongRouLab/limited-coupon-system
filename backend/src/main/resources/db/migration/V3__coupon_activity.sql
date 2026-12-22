CREATE TABLE coupon.coupon_activity (
    id uuid PRIMARY KEY,
    title varchar(120) NOT NULL CHECK (btrim(title) <> ''),
    total integer NOT NULL CHECK (total > 0),
    remaining integer NOT NULL CHECK (remaining BETWEEN 0 AND total),
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    face_value_twd integer NOT NULL CHECK (face_value_twd > 0),
    stock_state varchar(16) NOT NULL DEFAULT 'NEW'
        CHECK (stock_state IN ('NEW', 'READY', 'PAUSED')),
    version bigint NOT NULL DEFAULT 0,
    CHECK (starts_at < ends_at)
);

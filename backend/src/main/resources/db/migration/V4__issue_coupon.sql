CREATE TABLE coupon.issued_coupon (
    id uuid PRIMARY KEY,
    activity_id uuid NOT NULL REFERENCES coupon.coupon_activity(id),
    account_id uuid NOT NULL REFERENCES coupon.account(id),
    stream_event_id varchar(64) NOT NULL,
    issued_at timestamptz NOT NULL,
    CONSTRAINT issued_coupon_once_per_account UNIQUE (activity_id, account_id),
    CONSTRAINT issued_coupon_once_per_event UNIQUE (activity_id, stream_event_id)
);

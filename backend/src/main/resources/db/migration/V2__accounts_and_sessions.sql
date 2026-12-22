CREATE TABLE coupon.account (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE,
    password_hash text NOT NULL
);

CREATE TABLE coupon.refresh_session (
    family_hash bytea PRIMARY KEY,
    token_hash bytea NOT NULL UNIQUE,
    account_id uuid NOT NULL REFERENCES coupon.account(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX refresh_session_account ON coupon.refresh_session(account_id);
CREATE INDEX refresh_session_expiry ON coupon.refresh_session(expires_at);

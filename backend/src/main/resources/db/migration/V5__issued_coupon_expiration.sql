ALTER TABLE coupon.issued_coupon
    ADD COLUMN expires_at timestamptz,
    ADD COLUMN status varchar(16) NOT NULL DEFAULT 'UNUSED'
        CHECK (status IN ('UNUSED', 'USED', 'EXPIRED'));

-- 用 168 小時維持固定有效期，避免夏令時間改變七天的時數。
UPDATE coupon.issued_coupon
SET expires_at = issued_at + interval '168 hours',
    status = CASE WHEN issued_at + interval '168 hours' <= CURRENT_TIMESTAMP
                  THEN 'EXPIRED' ELSE 'UNUSED' END;

ALTER TABLE coupon.issued_coupon
    ALTER COLUMN expires_at SET NOT NULL,
    ADD CONSTRAINT issued_coupon_expiry_after_issue CHECK (expires_at > issued_at);

CREATE INDEX issued_coupon_owner_list
    ON coupon.issued_coupon (account_id, issued_at DESC, id DESC);
CREATE INDEX issued_coupon_unused_expiration
    ON coupon.issued_coupon (status, expires_at);

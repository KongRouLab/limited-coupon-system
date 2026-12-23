package lab.coupon.auth.entity;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "coupon", name = "refresh_session")
public class RefreshSession {
    public static final Duration LIFETIME = Duration.ofDays(7);

    @Id
    @Column(name = "family_hash")
    private byte[] familyHash;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "token_hash", nullable = false, unique = true)
    private byte[] tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected RefreshSession() {}

    public RefreshSession(byte[] familyHash, UUID accountId, byte[] tokenHash, Instant now) {
        this.familyHash = familyHash;
        this.accountId = accountId;
        rotate(tokenHash, now);
    }

    public void rotate(byte[] nextHash, Instant now) {
        tokenHash = nextHash;
        expiresAt = now.plus(LIFETIME);
    }

    public boolean activeAt(Instant now) { return expiresAt.isAfter(now); }
    public UUID accountId() { return accountId; }
}

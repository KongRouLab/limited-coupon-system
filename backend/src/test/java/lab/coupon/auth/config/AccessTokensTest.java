package lab.coupon.auth.config;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import static org.junit.jupiter.api.Assertions.*;

class AccessTokensTest {
    private final SecurityConfig config = new SecurityConfig();
    private final javax.crypto.SecretKey key = config.signingKey(Base64.getEncoder().encodeToString(new byte[32]));
    private final AccessTokens tokens = new AccessTokens(config.encoder(key));
    private final UUID user = UUID.randomUUID();

    @Test void subjectAndLifetime() {
        Jwt jwt = config.decoder(key).decode(tokens.issue(user, Instant.now()));
        assertEquals(user.toString(), jwt.getSubject());
        assertEquals(jwt.getIssuedAt().plusSeconds(900), jwt.getExpiresAt());
    }

    @Test void rejectsExpired() {
        String expired = tokens.issue(user, Instant.now().minusSeconds(901));
        assertThrows(JwtException.class, () -> config.decoder(key).decode(expired));
    }

    @Test void rejectsShortKey() {
        assertThrows(IllegalArgumentException.class, () -> config.signingKey("YWJj"));
    }
}

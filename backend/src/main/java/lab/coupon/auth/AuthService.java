package lab.coupon.auth;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService {
    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final AccessTokens tokens;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    AuthService(JdbcClient db, PasswordEncoder passwords, AccessTokens tokens) {
        this.db = db;
        this.passwords = passwords;
        this.tokens = tokens;
        dummyHash = passwords.encode(randomToken());
    }

    private record Account(UUID id, String passwordHash) {}
    record Session(String access, String refresh) {}

    void register(String email, String password) {
        int inserted = db.sql("""
                INSERT INTO coupon.account(id, email, password_hash) VALUES (?, ?, ?)
                ON CONFLICT (email) DO NOTHING
                """).params(UUID.randomUUID(), email.toLowerCase(Locale.ROOT), passwords.encode(password)).update();
        if (inserted == 0) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }

    Session login(String email, String password) {
        var account = db.sql("SELECT id, password_hash FROM coupon.account WHERE email = ?")
                .param(email.toLowerCase(Locale.ROOT)).query(Account.class).optional();
        boolean valid = passwords.matches(password, account.map(Account::passwordHash).orElse(dummyHash));
        if (!valid || account.isEmpty()) throw unauthorized();
        UUID id = account.get().id();
        String family = randomToken();
        String refresh = family + "." + randomToken();
        var session = new Session(tokens.issue(id, Instant.now()), refresh);
        db.sql("""
                INSERT INTO coupon.refresh_session(family_hash, token_hash, account_id, expires_at)
                VALUES (?, ?, ?, now() + interval '168 hours')
                """).params(hash(family), hash(refresh), id).update();
        return session;
    }

    @Transactional
    public Session refresh(String token) {
        String next = family(token) + "." + randomToken();
        // PostgreSQL rechecks the old hash after a competing UPDATE commits.
        var account = db.sql("""
                UPDATE coupon.refresh_session
                SET token_hash = ?, expires_at = now() + interval '168 hours'
                WHERE token_hash = ? AND expires_at > now() RETURNING account_id
                """).params(hash(next), hash(token)).query(UUID.class).optional()
                .orElseThrow(AuthService::unauthorized);
        return new Session(tokens.issue(account, Instant.now()), next);
    }

    void logout(String token) {
        // A request sent just before rotation must still revoke this login.
        db.sql("DELETE FROM coupon.refresh_session WHERE family_hash = ?")
                .param(hash(family(token))).update();
    }

    private static String family(String token) {
        int separator = token.indexOf('.');
        return separator < 0 ? "" : token.substring(0, separator);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] hash(String token) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}

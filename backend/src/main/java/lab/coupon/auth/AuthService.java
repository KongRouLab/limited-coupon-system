package lab.coupon.auth;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService {
    private final AccountRepository accounts;
    private final RefreshSessionRepository sessions;
    private final PasswordEncoder passwords;
    private final AccessTokens tokens;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    AuthService(AccountRepository accounts, RefreshSessionRepository sessions,
                PasswordEncoder passwords, AccessTokens tokens) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.passwords = passwords;
        this.tokens = tokens;
        dummyHash = passwords.encode(randomToken());
    }

    record Session(String access, String refresh) {}

    void register(String email, String password) {
        var account = new Account(email.toLowerCase(Locale.ROOT), passwords.encode(password));
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            // Concurrent signups are arbitrated by PostgreSQL's unique constraint.
            if (ex.getMostSpecificCause() instanceof java.sql.SQLException sql
                    && "23505".equals(sql.getSQLState())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT);
            }
            throw ex;
        }
    }

    Session login(String email, String password) {
        var account = accounts.findByEmail(email.toLowerCase(Locale.ROOT));
        boolean valid = passwords.matches(password, account.map(Account::passwordHash).orElse(dummyHash));
        if (!valid || account.isEmpty()) throw unauthorized();
        UUID id = account.get().id();
        String family = randomToken();
        String refresh = family + "." + randomToken();
        Instant now = Instant.now();
        var session = new Session(tokens.issue(id, now), refresh);
        sessions.save(new RefreshSession(hash(family), id, hash(refresh), now));
        return session;
    }

    @Transactional
    public Session refresh(String token) {
        var session = sessions.findByTokenHash(hash(token)).orElseThrow(AuthService::unauthorized);
        Instant now = Instant.now();
        if (!session.activeAt(now)) throw unauthorized();
        String next = family(token) + "." + randomToken();
        session.rotate(hash(next), now);
        return new Session(tokens.issue(session.accountId(), now), next);
    }

    @Transactional
    public void logout(String token) {
        sessions.revoke(hash(family(token)));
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

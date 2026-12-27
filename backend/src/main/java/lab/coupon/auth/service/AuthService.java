package lab.coupon.auth.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lab.coupon.auth.config.AccessTokens;
import lab.coupon.auth.entity.Account;
import lab.coupon.auth.entity.RefreshSession;
import lab.coupon.auth.repository.AccountRepository;
import lab.coupon.auth.repository.RefreshSessionRepository;
import lab.coupon.common.exception.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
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

    public static final java.time.Duration REFRESH_LIFETIME = RefreshSession.LIFETIME;
    public static final java.time.Duration ACCESS_LIFETIME = AccessTokens.TTL;

    public record Session(String access, String refresh) {}

    public void register(String email, String password) {
        Account account = new Account(email.toLowerCase(Locale.ROOT), passwords.encode(password));
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            // 同一 Email 並行註冊時由 PostgreSQL 的唯一約束裁定。
            // saveAndFlush 讓本方法能捕捉唯一鍵衝突，並將它轉成 HTTP 409。
            if (ex.getMostSpecificCause() instanceof java.sql.SQLException sql
                    && "23505".equals(sql.getSQLState())) {
                throw new BusinessException(BusinessException.Reason.CONFLICT);
            }
            throw ex;
        }
    }

    public Session login(String email, String password) {
        Optional<Account> account = accounts.findByEmail(email.toLowerCase(Locale.ROOT));
        // 帳號不存在時也驗證一次雜湊，減少登入耗時的差異。
        boolean valid = passwords.matches(password, account.map(Account::passwordHash).orElse(dummyHash));
        if (!valid || account.isEmpty()) {
            throw unauthorized();
        }
        UUID id = account.get().id();
        // family 在同一次登入內保持固定，完整憑證的後半段則會輪替。
        // 即使登出帶來輪替前的 Cookie，仍能透過 family 撤銷同一個工作階段。
        String family = randomToken();
        String refresh = family + "." + randomToken();
        Instant now = Instant.now();
        Session session = new Session(tokens.issue(id, now), refresh);
        sessions.save(new RefreshSession(hash(family), id, hash(refresh), now));
        return session;
    }

    @Transactional
    public Session refresh(String token) {
        RefreshSession session = sessions.findByTokenHash(hash(token)).orElseThrow(AuthService::unauthorized);
        Instant now = Instant.now();
        if (!session.activeAt(now)) {
            throw unauthorized();
        }
        String next = family(token) + "." + randomToken();
        // 交易提交時，JPA 會將輪替後的雜湊與期限寫回資料庫。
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

    private static BusinessException unauthorized() {
        return new BusinessException(BusinessException.Reason.UNAUTHENTICATED);
    }
}

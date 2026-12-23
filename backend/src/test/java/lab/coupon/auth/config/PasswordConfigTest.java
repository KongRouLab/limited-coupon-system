package lab.coupon.auth.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;

class PasswordConfigTest {
    private final PasswordEncoder passwords = new PasswordConfig().passwordEncoder();

    @Test void verifiesOnlyTheOriginalPassword() {
        String hash = passwords.encode("example phrase 密碼");
        assertTrue(hash.startsWith("$argon2id$"));
        assertTrue(passwords.matches("example phrase 密碼", hash));
        assertFalse(passwords.matches("example phrase", hash));
    }

    @Test void usesFreshSaltForEachAccount() {
        assertNotEquals(passwords.encode("same password"), passwords.encode("same password"));
    }
}

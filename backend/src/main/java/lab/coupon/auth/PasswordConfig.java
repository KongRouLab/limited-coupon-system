package lab.coupon.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class PasswordConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        // Salt and hash lengths in bytes, parallelism, memory in KiB, iterations.
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }
}

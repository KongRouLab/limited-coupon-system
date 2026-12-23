package lab.coupon.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class PasswordConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        // 參數依序為鹽值長度、雜湊長度、平行度、記憶體用量及迭代次數。
        // 前兩項以位元組計，記憶體用量以 KiB 計。
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }
}

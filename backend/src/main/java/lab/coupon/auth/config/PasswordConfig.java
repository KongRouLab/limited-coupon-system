package lab.coupon.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class PasswordConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(
                16,        // 鹽值長度（bytes）
                32,        // 雜湊長度（bytes）
                1,         // 平行度
                19 * 1024, // 記憶體（KiB）
                2          // 迭代次數
        );
    }
}

package lab.coupon.auth.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lab.coupon.auth.service.AccountService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {
    static final String ISSUER = "coupon-api";

    @Bean
    SecretKey signingKey(@Value("${JWT_SECRET}") String secret) {
        byte[] bytes = Base64.getDecoder().decode(secret);
        if (bytes.length != 32) {
            throw new IllegalArgumentException("JWT key must be 32 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder encoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder decoder(SecretKey key) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ZERO), jwt -> {
                    try {
                        java.util.UUID.fromString(jwt.getSubject());
                        return org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success();
                    } catch (IllegalArgumentException | NullPointerException invalid) {
                        return org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(
                                new org.springframework.security.oauth2.core.OAuth2Error("invalid_token"));
                    }
                }, new JwtIssuerValidator(ISSUER)));
        return decoder;
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http, JwtDecoder decoder, AccountService accounts) throws Exception {
        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 續期與登出會使用瀏覽器附帶的 Cookie，因此要求自訂標頭 X-Coupon-Request。
                // 跨來源帶此標頭會先觸發 CORS 預檢，目前沒有開放跨來源授權。
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(a -> a
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(
                                "/api/ready",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness",
                                "/api/auth/register",
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout"
                        ).permitAll()
                        .requestMatchers("/api/admin/**").access(currentRole(accounts, "ADMIN"))
                        .requestMatchers("/api/coupons/me", "/api/activities/{id}/claims/me")
                            .access(currentRole(accounts, "MEMBER"))
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder)))
                .build();
    }

    private AuthorizationManager<RequestAuthorizationContext> currentRole(AccountService accounts, String expected) {
        return (authentication, context) -> {
            Object principal = authentication.get().getPrincipal();
            boolean allowed = principal instanceof Jwt jwt && accounts.role(java.util.UUID.fromString(jwt.getSubject()))
                    .map(expected::equals).orElse(false);
            return new AuthorizationDecision(allowed);
        };
    }
}

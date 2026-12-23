package lab.coupon.auth.config;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

@Component
public record AccessTokens(JwtEncoder encoder) {
    public static final Duration TTL = Duration.ofMinutes(15);

    public String issue(UUID account, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(account.toString())
                .issuer(SecurityConfig.ISSUER).id(UUID.randomUUID().toString())
                .issuedAt(now).expiresAt(now.plus(TTL)).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}

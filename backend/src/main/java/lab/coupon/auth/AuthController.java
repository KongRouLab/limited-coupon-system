package lab.coupon.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
record AuthController(AuthService service, @Value("${COOKIE_SECURE:true}") boolean secure) {
    record Credentials(@NotBlank @Email @Size(max = 254) String email,
                       @NotBlank @Size(max = 256) String password) {}

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@Valid @RequestBody Credentials input) {
        if (input.password().codePointCount(0, input.password().length()) < 15) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        service.register(input.email(), input.password());
    }

    @PostMapping("/api/auth/login")
    ResponseEntity<?> login(@Valid @RequestBody Credentials input) {
        return response(service.login(input.email(), input.password()));
    }

    @PostMapping(value = "/api/auth/refresh", headers = "X-Coupon-Request=1")
    ResponseEntity<?> refresh(@CookieValue(name = "refresh", defaultValue = "") String token) {
        return response(service.refresh(token));
    }

    @PostMapping(value = "/api/auth/logout", headers = "X-Coupon-Request=1")
    ResponseEntity<Void> logout(@CookieValue(name = "refresh", defaultValue = "") String token) {
        service.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @GetMapping("/api/me")
    Map<String, String> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("id", jwt.getSubject());
    }

    private ResponseEntity<?> response(AuthService.Session session) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie(session.refresh(), RefreshSession.LIFETIME))
                .body(Map.of("accessToken", session.access(), "expiresIn", AccessTokens.TTL.toSeconds()));
    }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from("refresh", value).httpOnly(true).secure(secure)
                .path("/api/auth").sameSite("Strict").maxAge(age).build().toString();
    }
}

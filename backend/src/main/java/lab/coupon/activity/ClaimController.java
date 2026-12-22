package lab.coupon.activity;

import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
record ClaimController(ClaimService service) {
    record Body(String status, String eventId) {}

    @PostMapping("/api/activities/{id}/claims")
    ResponseEntity<Body> claim(@PathVariable UUID id, @RequestHeader("Idempotency-Key") String key,
                               @AuthenticationPrincipal Jwt jwt) {
        ClaimService.Result result = service.claim(ClaimRequest.from(id, jwt.getSubject(), key));
        ResponseEntity.BodyBuilder response = ResponseEntity.status(result.status())
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (result.retryAfterSeconds() > 0) {
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(result.retryAfterSeconds()));
        }
        return response.body(new Body(result.code(), result.eventId()));
    }
}

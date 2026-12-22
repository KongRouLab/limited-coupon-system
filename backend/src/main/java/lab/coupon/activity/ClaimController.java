package lab.coupon.activity;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
record ClaimController(ClaimService service, MeterRegistry metrics) {
    private static final Logger log = LoggerFactory.getLogger(ClaimController.class);

    record Body(String status, String eventId) {}

    @PostMapping("/api/activities/{id}/claims")
    ResponseEntity<Body> claim(@PathVariable UUID id, @RequestHeader("Idempotency-Key") String key,
                               @AuthenticationPrincipal Jwt jwt) {
        ClaimService.Result result = service.claim(ClaimRequest.from(id, jwt.getSubject(), key));
        metrics.counter("coupon.claim.requests", "outcome", result.code()).increment();
        if (result.eventId() != null) {
            log.atInfo().addKeyValue("activity.id", id).addKeyValue("event.id", result.eventId())
                    .log("Claim request queued");
        }
        ResponseEntity.BodyBuilder response = ResponseEntity.status(result.status())
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (result.retryAfterSeconds() > 0) {
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(result.retryAfterSeconds()));
        }
        return response.body(new Body(result.code(), result.eventId()));
    }
}

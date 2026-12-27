package lab.coupon.claim.controller;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import lab.coupon.claim.dto.ClaimRequest;
import lab.coupon.claim.dto.ClaimResponse;
import lab.coupon.claim.service.ClaimService;
import lab.coupon.common.web.AccountSubject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
record ClaimController(ClaimService service, MeterRegistry metrics) {
    private static final Logger log = LoggerFactory.getLogger(ClaimController.class);

    @PostMapping("/api/activities/{id}/claims")
    ResponseEntity<ClaimResponse> claim(@PathVariable UUID id, @RequestHeader("Idempotency-Key") String key,
                               @AuthenticationPrincipal Jwt jwt) {
        ClaimService.Result result = service.claim(new ClaimRequest(id, AccountSubject.parse(jwt.getSubject()), key));
        metrics.counter("coupon.claim.requests", "outcome", result.code()).increment();
        if (result.eventId() != null) {
            log.atInfo().addKeyValue("activity.id", id).addKeyValue("event.id", result.eventId())
                    .log("Claim request queued");
        } else {
            log.atDebug().addKeyValue("activity.id", id).addKeyValue("event.action", result.code())
                    .log("Claim not queued");
        }
        HttpStatus status = switch (result.status()) {
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            case QUEUED -> HttpStatus.ACCEPTED;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case REJECTED -> HttpStatus.CONFLICT;
        };
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status)
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (result.retryAfterSeconds() > 0) {
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(result.retryAfterSeconds()));
        }
        return response.body(new ClaimResponse(result.code(), result.eventId()));
    }
}

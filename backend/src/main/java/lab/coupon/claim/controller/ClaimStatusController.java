package lab.coupon.claim.controller;

import java.util.UUID;
import lab.coupon.claim.dto.ClaimResponse;
import lab.coupon.claim.service.ClaimStatusService;
import lab.coupon.common.web.AccountSubject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
record ClaimStatusController(ClaimStatusService service) {
    @GetMapping("/api/activities/{id}/claims/me")
    ResponseEntity<ClaimResponse> status(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.status(id, AccountSubject.parse(jwt.getSubject())));
    }
}

package lab.coupon.activity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
record ClaimStatusController(IssuedCouponRepository coupons, StringRedisTemplate redis) {
    @GetMapping("/api/activities/{id}/claims/me")
    ResponseEntity<ClaimController.Body> status(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        UUID account = ClaimRequest.accountFromSubject(jwt.getSubject());
        Optional<IssuedCoupon> issued = coupons.findByActivityIdAndAccountId(id, account);
        if (issued.isPresent()) return body("ISSUED", issued.get().streamEventId());

        try {
            Object stored = redis.opsForHash().get(ClaimStock.prefix(id) + "claims", account.toString());
            if (stored instanceof String receipt) {
                int separator = receipt.indexOf(':');
                if (separator < 0) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
                String eventId = receipt.substring(separator + 1);
                String stream = ClaimStock.prefix(id) + "events";
                // 有預扣紀錄且事件仍存在，代表已受理，但尚未查到正式發券紀錄。
                if (redis.opsForStream().range(stream, org.springframework.data.domain.Range.closed(eventId, eventId)).isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
                }
                return body("QUEUED", eventId);
            }
        } catch (DataAccessException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Claim status unavailable", failure);
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private ResponseEntity<ClaimController.Body> body(String status, String eventId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ClaimController.Body(status, eventId));
    }
}

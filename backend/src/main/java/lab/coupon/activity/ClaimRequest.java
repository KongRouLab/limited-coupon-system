package lab.coupon.activity;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

record ClaimRequest(UUID activityId, UUID accountId, String idempotencyKey) {
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9._~-]{1,128}");

    static ClaimRequest from(UUID activityId, String subject, String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Idempotency-Key");
        }
        return new ClaimRequest(activityId, accountFromSubject(subject), key);
    }

    static UUID accountFromSubject(String subject) {
        try {
            // 帳號由 Spring Security 驗證後的 JWT subject 提供。
            return UUID.fromString(subject);
        } catch (IllegalArgumentException | NullPointerException invalidSubject) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid account subject");
        }
    }
}

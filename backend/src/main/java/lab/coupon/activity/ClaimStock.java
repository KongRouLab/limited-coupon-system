package lab.coupon.activity;

import java.time.Instant;
import java.util.Objects;
import lab.coupon.observability.RequestTrace;
import org.slf4j.MDC;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
record ClaimStock(StringRedisTemplate redis) {
    private static final RedisScript<Long> RATE =
            RedisScript.of(new ClassPathResource("redis/claim-rate.lua"), Long.class);
    private static final RedisScript<String> CLAIM =
            RedisScript.of(new ClassPathResource("redis/claim.lua"), String.class);

    long retryAfterMillis(ClaimRequest request, int limit, long windowMs) {
        String key = prefix(request.activityId()) + "rate:" + request.accountId();
        Long result = redis.execute(RATE, List.of(key), Integer.toString(limit), Long.toString(windowMs));
        if (result == null) throw new IllegalStateException("Missing rate script result");
        return result;
    }

    String reserve(ClaimRequest request, CouponActivity activity) {
        String prefix = prefix(activity.id());
        return redis.execute(CLAIM, List.of(ActivityStock.key(activity.id()), prefix + "claims", prefix + "events"),
                request.accountId().toString(), request.idempotencyKey(), request.activityId().toString(),
                micros(activity.startsAt()), micros(activity.endsAt()), Integer.toString(activity.total()),
                activity.state().name(), Objects.toString(MDC.get(RequestTrace.FIELD), ""));
    }

    static String prefix(UUID id) {
        return "coupon:{" + id + "}:";
    }

    private static String micros(Instant time) {
        return Long.toString(Math.addExact(Math.multiplyExact(time.getEpochSecond(), 1_000_000),
                time.getNano() / 1_000));
    }
}

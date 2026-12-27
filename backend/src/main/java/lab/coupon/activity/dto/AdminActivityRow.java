package lab.coupon.activity.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminActivityRow(
        UUID id,
        String title,
        int total,
        int faceValueTwd,
        Instant startsAt,
        Instant endsAt,
        boolean published,
        long version,
        int issued,
        Integer remaining,
        Instant databaseAt,
        Instant redisAt
) {}

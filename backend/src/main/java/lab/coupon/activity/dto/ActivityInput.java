package lab.coupon.activity.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record ActivityInput(
        @NotBlank @Size(max = 120) String title,
        @Positive int total,
        @Positive int faceValueTwd,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        @PositiveOrZero long version
) {}

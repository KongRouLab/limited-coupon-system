package lab.coupon.coupon.dto;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public record ClaimEvent(UUID activityId, UUID accountId, String streamEventId) {
    private static final Pattern STREAM_ID = Pattern.compile("[0-9]{1,20}-[0-9]{1,20}");

    public ClaimEvent {
        Objects.requireNonNull(activityId, "activityId");
        Objects.requireNonNull(accountId, "accountId");
        if (streamEventId == null || !STREAM_ID.matcher(streamEventId).matches()) {
            throw new IllegalArgumentException("Invalid Redis Stream event ID");
        }
    }
}

package lab.coupon.admin.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminActionView(UUID id, UUID actor, String action, String target, Instant occurredAt) {}

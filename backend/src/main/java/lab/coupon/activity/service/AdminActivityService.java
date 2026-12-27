package lab.coupon.activity.service;

import java.time.Instant;
import java.util.UUID;
import lab.coupon.activity.dto.ActivityInput;
import lab.coupon.activity.entity.CouponActivity;
import lab.coupon.activity.repository.ActivityRepository;
import lab.coupon.admin.service.ActionService;
import lab.coupon.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminActivityService {
    private final ActivityRepository activities;
    private final ActionService actions;

    AdminActivityService(ActivityRepository activities, ActionService actions) {
        this.activities = activities;
        this.actions = actions;
    }

    static CouponActivity draft(ActivityInput input) {
        Instant start = input.startsAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        Instant end = input.endsAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        if (!start.isBefore(end)) {
            throw new BusinessException(BusinessException.Reason.INVALID_INPUT);
        }
        return CouponActivity.draft(input.title().strip(), input.total(), start, end, input.faceValueTwd());
    }

    public UUID create(ActivityInput input, UUID actor) {
        CouponActivity draft = draft(input);
        activities.save(draft);
        actions.record(actor, "CREATE_ACTIVITY", draft.id().toString());
        return draft.id();
    }

    private CouponActivity locked(UUID id) {
        return activities.findLockedById(id).orElseThrow(() -> new BusinessException(BusinessException.Reason.NOT_FOUND));
    }

    public void edit(UUID id, ActivityInput input, UUID actor) {
        CouponActivity draft = draft(input);
        long version = input.version();
        CouponActivity current = locked(id);
        if (current.published() || current.version() != version) {
            throw new BusinessException(BusinessException.Reason.CONFLICT);
        }
        current.revise(draft);
        actions.record(actor, "EDIT_ACTIVITY", id.toString());
    }

    public void publish(UUID id, long version, UUID actor) {
        CouponActivity current = locked(id);
        if (current.published()) {
            return;
        }
        if (current.version() != version) {
            throw new BusinessException(BusinessException.Reason.CONFLICT);
        }
        current.publish();
        actions.record(actor, "PUBLISH_ACTIVITY", id.toString());
    }
}

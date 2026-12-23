package lab.coupon.activity.service;

import java.util.UUID;
import lab.coupon.activity.repository.ActivityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityInventoryService {
    private final ActivityRepository activities;

    public ActivityInventoryService(ActivityRepository activities) {
        this.activities = activities;
    }

    @FunctionalInterface
    public interface LockedStock {
        void confirmIssue();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public LockedStock lockForIssue(UUID id) {
        return activities.findLockedById(id).orElseThrow()::confirmIssue;
    }

    public int faceValue(UUID id) {
        return activities.findById(id).orElseThrow().faceValueTwd();
    }
}

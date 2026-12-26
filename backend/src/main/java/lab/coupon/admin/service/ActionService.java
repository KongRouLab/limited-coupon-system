package lab.coupon.admin.service;

import lab.coupon.observability.TransactionLog;
import org.slf4j.event.Level;
import java.util.UUID;
import lab.coupon.admin.dto.AdminActionView;
import lab.coupon.admin.dto.AdminPage;
import lab.coupon.admin.entity.AdminAction;
import lab.coupon.admin.repository.ActionRepository;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActionService {
    private final ActionRepository actions;

    ActionService(ActionRepository actions) {
        this.actions = actions;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actor, String action, String target) {
        AdminAction saved = actions.save(new AdminAction(actor, action, target));
        TransactionLog.track(action, "audit.id", saved.view().id(), Level.INFO);
    }

    public AdminPage<AdminActionView> list(int page) {
        Slice<AdminAction> rows = actions.findAll(AdminPage.request(page, Sort.by("occurredAt", "id").descending()));
        return new AdminPage<>(rows.map(AdminAction::view).getContent(), page, rows.hasNext());
    }
}

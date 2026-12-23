package lab.coupon.admin.repository;

import java.util.UUID;
import lab.coupon.admin.entity.AdminAction;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActionRepository extends JpaRepository<AdminAction, UUID> {}

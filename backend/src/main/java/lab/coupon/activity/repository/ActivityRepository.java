package lab.coupon.activity.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import lab.coupon.activity.entity.CouponActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface ActivityRepository extends JpaRepository<CouponActivity, UUID> {
    java.util.List<CouponActivity> findByPublishedTrue(org.springframework.data.domain.Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CouponActivity> findLockedById(UUID id);
}

package lab.coupon.activity;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface ActivityRepository extends JpaRepository<CouponActivity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CouponActivity> findLockedById(UUID id);
}

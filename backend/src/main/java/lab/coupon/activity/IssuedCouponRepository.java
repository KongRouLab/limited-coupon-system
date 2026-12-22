package lab.coupon.activity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface IssuedCouponRepository extends JpaRepository<IssuedCoupon, UUID> {
    Optional<IssuedCoupon> findByActivityIdAndAccountId(UUID activityId, UUID accountId);
}

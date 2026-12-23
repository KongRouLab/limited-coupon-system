package lab.coupon.coupon.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lab.coupon.coupon.dto.CouponSummary;
import lab.coupon.coupon.entity.CouponStatus;
import lab.coupon.coupon.entity.IssuedCoupon;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface IssuedCouponRepository extends JpaRepository<IssuedCoupon, UUID> {
    Optional<IssuedCoupon> findByActivityIdAndAccountId(UUID activityId, UUID accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<IssuedCoupon> findLockedByIdAndAccountId(UUID id, UUID accountId);

    @Query("""
            select new lab.coupon.coupon.dto.CouponSummary(c.id, c.activityId, a.title, a.faceValueTwd,
                c.issuedAt, c.expiresAt, c.status)
            from IssuedCoupon c join CouponActivity a on a.id = c.activityId
            where c.accountId = :accountId
            order by c.issuedAt desc, c.id desc
            """)
    Slice<CouponSummary> findOwned(UUID accountId, Pageable pageable);

    @Modifying
    @Query("""
            update IssuedCoupon c set c.status = :expired
            where c.status = :unused and c.expiresAt <= :now
            """)
    int expireUnused(Instant now, CouponStatus unused, CouponStatus expired);
}

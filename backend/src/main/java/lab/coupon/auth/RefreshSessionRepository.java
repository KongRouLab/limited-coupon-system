package lab.coupon.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

interface RefreshSessionRepository extends JpaRepository<RefreshSession, byte[]> {
    // Hold the row lock until rotation commits, including the expiry check.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshSession> findByTokenHash(byte[] tokenHash);

    @Modifying
    @Query("delete from RefreshSession s where s.familyHash = :familyHash")
    void revoke(byte[] familyHash);
}

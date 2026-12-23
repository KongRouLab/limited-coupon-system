package lab.coupon.auth.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import lab.coupon.auth.entity.RefreshSession;
import org.springframework.data.jpa.repository.*;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, byte[]> {
    // 查詢時取得列鎖，直到有效期檢查與憑證輪替所在的交易提交。
    // 兩個請求若共用舊憑證，第二個會等待，提交後舊雜湊便無法再匹配。
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshSession> findByTokenHash(byte[] tokenHash);

    @Modifying
    @Query("delete from RefreshSession s where s.familyHash = :familyHash")
    void revoke(byte[] familyHash);
}

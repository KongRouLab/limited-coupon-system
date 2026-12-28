package lab.coupon.auth.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import lab.coupon.auth.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    @Query("select a.role from Account a where a.id = ?1")
    Optional<String> findRoleById(UUID id);

    Optional<Account> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findLockedById(UUID id);

    // 直接檢查 coupon schema 是否存在，即使帳號資料表是空的也能完成就緒檢查。
    @NativeQuery("SELECT to_regnamespace('coupon') IS NOT NULL")
    boolean schemaReady();
}

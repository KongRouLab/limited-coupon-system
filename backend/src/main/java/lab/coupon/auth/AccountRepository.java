package lab.coupon.auth;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    Optional<Account> findByEmail(String email);

    // PostgreSQL schema lookup works even before the first account exists.
    @NativeQuery("SELECT to_regnamespace('coupon') IS NOT NULL")
    boolean schemaReady();
}

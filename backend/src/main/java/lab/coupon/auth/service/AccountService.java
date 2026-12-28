package lab.coupon.auth.service;

import java.util.Optional;
import java.util.UUID;
import lab.coupon.auth.entity.Account;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.auth.repository.AccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {
    private final AccountRepository accounts;

    AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public boolean schemaReady() {
        return accounts.schemaReady();
    }

    public Optional<String> role(UUID id) {
        return accounts.findRoleById(id);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForCheckout(UUID id) {
        requireMember(accounts.findLockedById(id).map(Account::role));
    }

    public void requireMember(UUID id) {
        requireMember(role(id));
    }

    private static void requireMember(Optional<String> role) {
        String current = role.orElseThrow(() -> new BusinessException(BusinessException.Reason.UNAUTHENTICATED));
        if (!"MEMBER".equals(current)) {
            throw new BusinessException(BusinessException.Reason.FORBIDDEN);
        }
    }
}

package lab.coupon.auth.service;

import java.util.Optional;
import java.util.UUID;
import lab.coupon.auth.entity.Account;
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
        return accounts.findById(id).map(Account::role);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockForCheckout(UUID id) {
        return accounts.findLockedById(id).isPresent();
    }
}

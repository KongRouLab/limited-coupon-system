package lab.coupon;

import lab.coupon.auth.AccountRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
record ReadinessController(AccountRepository accounts) {
    @GetMapping("/api/ready")
    public boolean ready() {
        return accounts.schemaReady();
    }
}

package lab.coupon.auth.controller;

import lab.coupon.auth.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
record ReadinessController(AccountService accounts) {
    @GetMapping("/api/ready")
    public boolean ready() {
        return accounts.schemaReady();
    }
}

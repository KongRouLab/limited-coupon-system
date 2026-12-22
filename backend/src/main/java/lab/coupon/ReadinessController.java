package lab.coupon;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
record ReadinessController(JdbcClient db) {
    @GetMapping("/api/ready")
    public boolean ready() {
        return db.sql("SELECT to_regnamespace('coupon') IS NOT NULL")
                .query(Boolean.class).single();
    }
}

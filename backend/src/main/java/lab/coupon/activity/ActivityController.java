package lab.coupon.activity;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/activities")
record ActivityController(ActivityService service) {
    @GetMapping
    List<CouponActivity.View> list(@RequestParam(defaultValue = "0") int page) {
        return service.list(page);
    }

    @GetMapping("/{id}")
    CouponActivity.View detail(@PathVariable UUID id) {
        return service.detail(id);
    }
}

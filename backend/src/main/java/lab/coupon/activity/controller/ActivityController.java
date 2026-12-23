package lab.coupon.activity.controller;

import java.util.List;
import java.util.UUID;
import lab.coupon.activity.dto.ActivityView;
import lab.coupon.activity.service.ActivityService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/activities")
record ActivityController(ActivityService service) {
    @GetMapping
    List<ActivityView> list(@RequestParam(defaultValue = "0") int page) {
        return service.list(page);
    }

    @GetMapping("/{id}")
    ActivityView detail(@PathVariable UUID id) {
        return service.detail(id);
    }
}

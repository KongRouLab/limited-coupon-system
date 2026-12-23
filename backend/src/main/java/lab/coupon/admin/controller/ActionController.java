package lab.coupon.admin.controller;

import lab.coupon.admin.dto.AdminActionView;
import lab.coupon.admin.dto.AdminPage;
import lab.coupon.admin.service.ActionService;
import org.springframework.web.bind.annotation.*;

@RestController
record ActionController(ActionService actions) {
    @GetMapping("/api/admin/actions")
    AdminPage<AdminActionView> list(@RequestParam(defaultValue = "0") int page) {
        return actions.list(page);
    }
}

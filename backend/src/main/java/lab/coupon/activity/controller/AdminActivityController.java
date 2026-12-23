package lab.coupon.activity.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lab.coupon.activity.dto.ActivityInput;
import lab.coupon.activity.dto.AdminActivityRow;
import lab.coupon.activity.service.AdminActivityQueryService;
import lab.coupon.activity.service.AdminActivityService;
import lab.coupon.admin.dto.AdminPage;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/activities")
record AdminActivityController(AdminActivityQueryService query, AdminActivityService service) {
    @GetMapping
    AdminPage<AdminActivityRow> list(@RequestParam(defaultValue = "0") int page) {
        return query.list(page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    UUID create(@Valid @RequestBody ActivityInput input, @AuthenticationPrincipal Jwt jwt) {
        return service.create(input, UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/{id}")
    void edit(@PathVariable UUID id, @Valid @RequestBody ActivityInput input, @AuthenticationPrincipal Jwt jwt) {
        service.edit(id, input, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/{id}/publish")
    void publish(@PathVariable UUID id, @RequestParam long version, @AuthenticationPrincipal Jwt jwt) {
        service.publish(id, version, UUID.fromString(jwt.getSubject()));
    }
}

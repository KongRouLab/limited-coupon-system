package lab.coupon.coupon.scheduler;

import lab.coupon.coupon.service.CouponExpiration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
record CouponExpirationScheduler(CouponExpiration task) {
    @Scheduled(fixedDelayString = "${coupon.expiration.poll-ms:60000}")
    public void expireDueCoupons() {
        task.expireDueCoupons();
    }
}

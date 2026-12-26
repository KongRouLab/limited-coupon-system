package lab.coupon.coupon.scheduler;

import lab.coupon.coupon.service.CouponExpiration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
record CouponExpirationScheduler(CouponExpiration task) {
    @Scheduled(fixedDelayString = "${coupon.expiration.poll-ms:60000}")
    public void expireDueCoupons() {
        long start = System.nanoTime();
        int count = task.expireDueCoupons();
        org.slf4j.LoggerFactory.getLogger(CouponExpirationScheduler.class)
                .atLevel(count > 0 ? org.slf4j.event.Level.INFO : org.slf4j.event.Level.DEBUG)
                .addKeyValue("coupon.count", count).addKeyValue("event.duration", System.nanoTime() - start)
                .log("Coupon expiration completed");
    }
}

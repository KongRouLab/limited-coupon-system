package lab.coupon.claim.scheduler;

import lab.coupon.claim.messaging.ClaimRelay;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
record ClaimRelayScheduler(ClaimRelay task) {
    @Scheduled(fixedDelayString = "${coupon.relay.poll-ms:1000}")
    public void poll() {
        task.poll();
    }
}

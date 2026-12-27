package lab.coupon.claim.messaging;

import java.nio.charset.StandardCharsets;
import lab.coupon.claim.messaging.config.ClaimMessaging;
import lab.coupon.coupon.dto.ClaimEvent;
import lab.coupon.coupon.service.CouponIssuer;
import lab.coupon.observability.RequestTrace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;

@Component
record ClaimConsumer(CouponIssuer issuer) {
    private static final Logger log = LoggerFactory.getLogger(ClaimConsumer.class);

    @RabbitListener(queues = ClaimMessaging.QUEUE, containerFactory = "claimListenerFactory")
    public void consume(Message message) throws InterruptedException {
        ClaimEvent event = ClaimPublisher.decode(new String(message.getBody(), StandardCharsets.UTF_8));
        String trace = message.getMessageProperties().getHeader("coupon-trace-id");
        if (trace == null) {
            issue(event);
        } else {
            try (MDC.MDCCloseable ignored = MDC.putCloseable(RequestTrace.FIELD, trace)) {
                issue(event);
            }
        }
    }

    private void issue(ClaimEvent event) throws InterruptedException {
        // 只重試暫時性資料庫錯誤。每次呼叫 issuer 都建立新交易，耗盡後交給死信佇列。
        for (int attempt = 1; ; attempt++) {
            try {
                issuer.issue(event);
                log.atInfo().addKeyValue("activity.id", event.activityId())
                        .addKeyValue("event.id", event.streamEventId()).log("Claim delivery committed");
                return;
            } catch (TransientDataAccessException failure) {
                if (attempt == 3) {
                    throw failure;
                }
                Thread.sleep(500L * attempt);
            }
        }
    }
}

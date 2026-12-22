package lab.coupon.activity;

import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.dao.TransientDataAccessException;

@Component
record ClaimConsumer(CouponIssuer issuer) {
    @RabbitListener(queues = ClaimMessaging.QUEUE, containerFactory = "claimListenerFactory")
    public void consume(Message message) throws InterruptedException {
        ClaimEvent event = ClaimPublisher.decode(new String(message.getBody(), StandardCharsets.UTF_8));
        // 只重試暫時性資料庫錯誤。每次呼叫 issuer 都建立新交易，耗盡後交給死信佇列。
        for (int attempt = 1; ; attempt++) {
            try {
                issuer.issue(event);
                return;
            } catch (TransientDataAccessException failure) {
                if (attempt == 3) throw failure;
                Thread.sleep(500L * attempt);
            }
        }
    }
}

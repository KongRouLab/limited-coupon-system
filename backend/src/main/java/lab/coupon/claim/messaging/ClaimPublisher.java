package lab.coupon.claim.messaging;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lab.coupon.claim.messaging.config.ClaimMessaging;
import lab.coupon.coupon.dto.ClaimEvent;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public record ClaimPublisher(RabbitTemplate rabbit) {
    void publish(ClaimEvent event, String trace) throws Exception {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_TEXT_PLAIN);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setMessageId(event.activityId() + "/" + event.streamEventId());
        if (trace != null && !trace.isBlank()) {
            properties.setHeader("coupon-trace-id", trace);
        }
        Message message = new Message(encode(event).getBytes(StandardCharsets.UTF_8), properties);
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.send("", ClaimMessaging.QUEUE, message, correlation);
        // Broker 確認收到訊息仍可能伴隨無法路由的退回，兩者都要檢查。
        CorrelationData.Confirm confirm = correlation.getFuture().get(3, TimeUnit.SECONDS);
        if (!confirm.isAck() || correlation.getReturned() != null) {
            throw new IllegalStateException("RabbitMQ did not route the claim");
        }
    }

    public static String encode(ClaimEvent event) {
        return event.activityId() + "\n" + event.accountId() + "\n" + event.streamEventId();
    }

    public static ClaimEvent decode(String payload) {
        String[] fields = payload.split("\n", -1);
        if (fields.length != 3) {
            throw new IllegalArgumentException("Invalid claim event");
        }
        return new ClaimEvent(
                UUID.fromString(fields[0]), // activityId
                UUID.fromString(fields[1]), // accountId
                fields[2]                   // streamEventId
        );
    }
}

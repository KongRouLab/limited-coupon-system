package lab.coupon.claim.messaging;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lab.coupon.coupon.dto.ClaimEvent;
import lab.coupon.coupon.service.CouponIssuer;
import lab.coupon.observability.RequestTrace;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.dao.TransientDataAccessResourceException;

import static org.junit.jupiter.api.Assertions.*;

import static org.mockito.Mockito.*;

class ClaimConsumerTest {
    @Test void retriesKeepTraceAndClearItAtExhaustion() {
        String trace = UUID.randomUUID().toString();
        ClaimEvent event = new ClaimEvent(UUID.randomUUID(), UUID.randomUUID(), "123-0");
        Message message = new Message(ClaimPublisher.encode(event).getBytes(StandardCharsets.UTF_8));
        message.getMessageProperties().setHeader("coupon-trace-id", trace);
        CouponIssuer issuer = mock(CouponIssuer.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        when(issuer.issue(event)).thenAnswer(call -> {
            assertEquals(trace, MDC.get(RequestTrace.FIELD));
            throw new TransientDataAccessResourceException("unavailable");
        });
        assertThrows(TransientDataAccessResourceException.class, () -> new ClaimConsumer(issuer).consume(message));
        verify(issuer, times(3)).issue(event);
        assertNull(MDC.get(RequestTrace.FIELD));
    }
}

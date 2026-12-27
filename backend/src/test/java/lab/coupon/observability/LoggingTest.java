package lab.coupon.observability;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.ServletException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;

class LoggingTest {
    @Test void securityShortCircuitHasTraceAndClearsContext() throws Exception {
        for (int status : new int[]{401, 403}) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            new RequestTrace().doFilter(new MockHttpServletRequest("GET", "/api/me"), response, (req, res) -> {
                String id = response.getHeader("X-Request-Id");
                assertEquals(UUID.fromString(id).toString(), MDC.get(RequestTrace.FIELD));
                response.sendError(status);
            });
            assertEquals(status, response.getStatus());
            assertNull(MDC.get(RequestTrace.FIELD));
        }
    }

    @Test void failureIsPropagatedWithoutLoggingSecrets() {
        Logger logger = (Logger) LoggerFactory.getLogger(RequestTrace.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);
        try {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/secret");
            request.addHeader("Authorization", "secret");
            ServletException failure = new ServletException("secret");
            assertSame(failure, assertThrows(ServletException.class, () -> new RequestTrace().doFilter(
                    request, new MockHttpServletResponse(), (req, res) -> { throw failure; })));
            ILoggingEvent event = events.list.getFirst();
            assertEquals(ch.qos.logback.classic.Level.ERROR, event.getLevel());
            assertFalse((event.getFormattedMessage() + event.getKeyValuePairs()).contains("secret"));
            assertNull(event.getThrowableProxy());
            assertNull(MDC.get(RequestTrace.FIELD));
        } finally {
            logger.detachAppender(events);
        }
    }

    @Test void transactionOutcomeIsOnlyLoggedAfterCompletion() {
        Logger logger = (Logger) LoggerFactory.getLogger(TransactionLog.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);
        ch.qos.logback.classic.Level previous = logger.getLevel();
        logger.setLevel(ch.qos.logback.classic.Level.DEBUG);
        TransactionSynchronizationManager.initSynchronization();
        try {
            TransactionLog.track("checkout.created", "order.id", UUID.randomUUID(), Level.INFO);
            TransactionLog.track("stock.pause", "activity.id", UUID.randomUUID(), Level.WARN);
            assertTrue(events.list.isEmpty());
            TransactionSynchronizationManager.getSynchronizations().getFirst()
                    .afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertEquals(1, events.list.size());
            assertTrue(events.list.getFirst().getKeyValuePairs().toString().contains("rolled_back"));
            TransactionSynchronizationManager.getSynchronizations().getLast()
                    .afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            assertTrue(events.list.getLast().getKeyValuePairs().toString().contains("committed"));
        } finally {
            logger.setLevel(previous);
            TransactionSynchronizationManager.clearSynchronization();
            logger.detachAppender(events);
        }
    }
}

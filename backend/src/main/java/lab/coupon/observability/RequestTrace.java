package lab.coupon.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestTrace extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RequestTrace.class);
    public static final String FIELD = "trace.id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String trace = UUID.randomUUID().toString();
        response.setHeader("X-Request-Id", trace);
        try (MDC.MDCCloseable ignored = MDC.putCloseable(FIELD, trace)) {
            long start = System.nanoTime();
            Throwable failure = null;
            try {
                chain.doFilter(request, response);
            } catch (IOException | ServletException | RuntimeException ex) {
                failure = ex.getCause() == null ? ex : ex.getCause();
                throw ex;
            } finally {
                Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                String route = pattern == null ? "unmapped" : pattern.toString();
                int status = failure == null ? response.getStatus() : 500;
                Level level = status >= 500 ? Level.ERROR
                        : route.startsWith("/api/auth/") || status == 403 ? Level.INFO : Level.DEBUG;
                log.atLevel(level).addKeyValue("http.route", route)
                        .addKeyValue("http.request.method", request.getMethod())
                        .addKeyValue("http.response.status_code", status)
                        .addKeyValue("event.duration", System.nanoTime() - start)
                        .addKeyValue("error.type", failure == null ? null : failure.getClass().getName())
                        .log("HTTP request completed");
            }
        }
    }
}

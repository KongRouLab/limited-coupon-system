package lab.coupon.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RequestTrace extends OncePerRequestFilter {
    public static final String FIELD = "trace.id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String trace = UUID.randomUUID().toString();
        response.setHeader("X-Request-Id", trace);
        try (MDC.MDCCloseable ignored = MDC.putCloseable(FIELD, trace)) {
            chain.doFilter(request, response);
        }
    }
}

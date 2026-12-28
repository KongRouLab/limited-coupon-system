package lab.coupon.common.web;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import lab.coupon.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    Map<String, String> handle(BusinessException failure, HttpServletResponse response) throws IOException {
        if (failure.reason() == BusinessException.Reason.CATALOG_CHANGED) {
            response.setStatus(HttpStatus.CONFLICT.value());
            return Map.of("code", "CATALOG_CHANGED");
        }
        HttpStatus status = switch (failure.reason()) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT, CATALOG_CHANGED -> HttpStatus.CONFLICT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        // 保留原本 ResponseStatusException 經 servlet 錯誤分派的回應格式。
        response.sendError(status.value(), failure.getMessage());
        return null;
    }
}

package lab.coupon.common.web;

import java.io.IOException;
import java.util.Map;
import lab.coupon.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;

class ApiExceptionHandlerTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test void mapsBusinessFailuresWithoutExposingCauses() throws IOException {
        Map<BusinessException.Reason, Integer> expected = Map.of(
                BusinessException.Reason.INVALID_INPUT, 400,
                BusinessException.Reason.UNAUTHENTICATED, 401,
                BusinessException.Reason.FORBIDDEN, 403,
                BusinessException.Reason.NOT_FOUND, 404,
                BusinessException.Reason.CONFLICT, 409,
                BusinessException.Reason.UNAVAILABLE, 503);
        for (Map.Entry<BusinessException.Reason, Integer> entry : expected.entrySet()) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertNull(handler.handle(new BusinessException(entry.getKey(), null,
                    new IllegalStateException("internal")), response));
            assertEquals(entry.getValue(), response.getStatus());
            assertNull(response.getErrorMessage());
        }
    }

    @Test void catalogChangeHasStableRetryCode() throws IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertEquals(Map.of("code", "CATALOG_CHANGED"),
                handler.handle(new BusinessException(BusinessException.Reason.CATALOG_CHANGED), response));
        assertEquals(409, response.getStatus());
    }
}

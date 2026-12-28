package lab.coupon.claim.service;

import java.util.UUID;
import lab.coupon.activity.service.ActivityService;
import lab.coupon.auth.service.AccountService;
import lab.coupon.claim.dto.ClaimRequest;
import lab.coupon.claim.redis.ClaimStock;
import lab.coupon.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class ClaimServiceTest {
    @Test void rateLimitPrecedesRoleCheckAndForbiddenRequestsNeverReserve() {
        AccountService accounts = mock(AccountService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        ClaimStock stock = mock(ClaimStock.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        ActivityService activities = mock(ActivityService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        ClaimService service = new ClaimService(activities, null, stock, accounts, 5, 10000);
        ClaimRequest request = new ClaimRequest(UUID.randomUUID(), UUID.randomUUID(), "one");
        when(stock.retryAfterMillis(request, 5, 10000)).thenReturn(1000L, 0L);
        assertEquals(ClaimService.Outcome.RATE_LIMITED, service.claim(request).status());
        verifyNoInteractions(accounts);
        doThrow(new BusinessException(BusinessException.Reason.FORBIDDEN))
                .when(accounts).requireMember(request.accountId());
        assertEquals(BusinessException.Reason.FORBIDDEN,
                assertThrows(BusinessException.class, () -> service.claim(request)).reason());
        verifyNoInteractions(activities);
        verify(stock, never()).reserve(any(), any());
    }

    @Test void queuedHasStableEventId() {
        assertEquals(new ClaimService.Result(ClaimService.Outcome.QUEUED, "QUEUED", "123-0", 0),
                ClaimService.response("QUEUED:123-0"));
    }

    @Test void soldOutIsRejected() {
        assertEquals(ClaimService.Outcome.REJECTED, ClaimService.response("SOLD_OUT").status());
    }

    @Test void unavailableIsRetryable() {
        assertEquals(ClaimService.Outcome.UNAVAILABLE, ClaimService.response("UNAVAILABLE").status());
        assertEquals(ClaimService.Outcome.UNAVAILABLE, ClaimService.response(null).status());
    }
}

package lab.coupon.activity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MyCouponsControllerTest {
    private final IssuedCouponRepository coupons = mock(IssuedCouponRepository.class);
    private final MyCouponsController controller = new MyCouponsController(coupons);
    private final UUID owner = UUID.randomUUID();
    private final Jwt jwt = Jwt.withTokenValue("test")
            .header("alg", "HS256").subject(owner.toString()).build();

    @Test void readsOnlyAuthenticatedAccountAndReportsNextPage() {
        PageRequest page = PageRequest.of(1, 20);
        when(coupons.findOwned(owner, page)).thenReturn(new SliceImpl<>(List.of(), page, true));

        MyCouponsController.Result result = controller.list(1, jwt).getBody();

        assertNotNull(result);
        assertEquals(1, result.page());
        assertTrue(result.hasNext());
        verify(coupons).findOwned(owner, page);
    }

    @Test void rejectsNegativePageWithoutQueryingRepository() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> controller.list(-1, jwt));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(coupons);
    }
}

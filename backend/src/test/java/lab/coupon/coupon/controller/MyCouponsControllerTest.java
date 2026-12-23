package lab.coupon.coupon.controller;

import java.util.List;
import java.util.UUID;
import lab.coupon.coupon.repository.IssuedCouponRepository;
import lab.coupon.coupon.service.CouponQueryService;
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
    private final MyCouponsController controller = new MyCouponsController(new CouponQueryService(coupons));
    private final UUID owner = UUID.randomUUID();
    private final Jwt jwt = Jwt.withTokenValue("test")
            .header("alg", "HS256").subject(owner.toString()).build();

    @Test void readsOnlyAuthenticatedAccountAndReportsNextPage() {
        PageRequest page = PageRequest.of(1, 20);
        when(coupons.findOwned(owner, page)).thenReturn(new SliceImpl<>(List.of(), page, true));

        CouponQueryService.Result result = controller.list(1, jwt).getBody();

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

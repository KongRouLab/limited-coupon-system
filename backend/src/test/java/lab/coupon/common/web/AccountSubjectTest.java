package lab.coupon.common.web;

import lab.coupon.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AccountSubjectTest {
    @Test void rejectsSubjectThatIsNotAnAccountId() {
        BusinessException error = assertThrows(BusinessException.class,
                () -> AccountSubject.parse("not-a-uuid"));
        assertEquals(BusinessException.Reason.UNAUTHENTICATED, error.reason());
    }
}

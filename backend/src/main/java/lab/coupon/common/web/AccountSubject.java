package lab.coupon.common.web;

import java.util.UUID;
import lab.coupon.common.exception.BusinessException;

public final class AccountSubject {
    private AccountSubject() {}

    public static UUID parse(String subject) {
        try {
            // 帳號由 Spring Security 驗證後的 JWT subject 提供。
            return UUID.fromString(subject);
        } catch (IllegalArgumentException | NullPointerException invalidSubject) {
            throw new BusinessException(BusinessException.Reason.UNAUTHENTICATED, "Invalid account subject");
        }
    }
}

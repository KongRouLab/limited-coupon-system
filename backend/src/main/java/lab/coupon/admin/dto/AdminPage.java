package lab.coupon.admin.dto;

import java.util.List;
import lab.coupon.common.exception.BusinessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public record AdminPage<T>(List<T> items, int page, boolean hasNext) {
    public static PageRequest request(int page, Sort sort) {
        if (page < 0 || page > Integer.MAX_VALUE / 20) {
            throw new BusinessException(BusinessException.Reason.INVALID_INPUT);
        }
        return PageRequest.of(page, 20, sort);
    }
}

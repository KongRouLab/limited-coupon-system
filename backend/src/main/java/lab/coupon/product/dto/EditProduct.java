package lab.coupon.product.dto;

import jakarta.validation.constraints.*;

public record EditProduct(@NotBlank @Size(max = 120) String name, @Positive int unitPriceTwd,
                @NotNull Boolean listed, @NotNull @PositiveOrZero Long version) {}

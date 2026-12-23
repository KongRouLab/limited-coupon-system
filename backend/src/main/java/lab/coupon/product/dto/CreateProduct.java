package lab.coupon.product.dto;

import jakarta.validation.constraints.*;

public record CreateProduct(@NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,39}") String sku,
                  @NotBlank @Size(max = 120) String name, @Positive int unitPriceTwd) {}

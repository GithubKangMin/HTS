package com.stockhts.backend.dto.order;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OrderModifyRequest(
    @NotBlank String orderId,
    @NotBlank String clientOrderId,
    @NotNull @Min(1) Long qty,
    @NotNull BigDecimal price,
    boolean confirmAccepted
) {
}

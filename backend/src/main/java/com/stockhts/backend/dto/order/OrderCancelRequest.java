package com.stockhts.backend.dto.order;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record OrderCancelRequest(
    @NotBlank String orderId,
    @NotBlank String clientOrderId,
    @Min(0) long cancelQty,
    boolean confirmAccepted
) {
}

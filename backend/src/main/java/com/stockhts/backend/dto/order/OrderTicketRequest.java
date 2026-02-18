package com.stockhts.backend.dto.order;

import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.entity.enums.OrderSide;
import com.stockhts.backend.entity.enums.PriceType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OrderTicketRequest(
    @NotBlank String symbol,
    @NotNull OrderSide side,
    @NotNull @Min(1) Long qty,
    @NotNull PriceType priceType,
    BigDecimal price,
    @NotNull ExchangeType exchange,
    @NotBlank String tif,
    @NotBlank String clientOrderId,
    boolean confirmAccepted
) {
}

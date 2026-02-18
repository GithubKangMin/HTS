package com.stockhts.backend.dto.market;

import com.stockhts.backend.entity.enums.ExchangeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MarketSubscriptionRequest(
    @NotBlank String symbol,
    @NotNull ExchangeType exchange
) {
}

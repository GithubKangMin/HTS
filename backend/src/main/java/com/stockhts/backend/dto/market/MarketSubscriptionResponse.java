package com.stockhts.backend.dto.market;

import com.stockhts.backend.entity.enums.ExchangeType;

public record MarketSubscriptionResponse(
    String symbol,
    ExchangeType exchange
) {
}

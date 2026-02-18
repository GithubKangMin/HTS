package com.stockhts.backend.dto.symbol;

import com.stockhts.backend.entity.enums.ExchangeType;

public record SymbolSearchItemResponse(
    String symbol,
    String name,
    ExchangeType exchange,
    String assetClass
) {
}


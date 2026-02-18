package com.stockhts.backend.dto.order;

import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.entity.enums.OrderSide;
import com.stockhts.backend.entity.enums.OrderStatus;
import com.stockhts.backend.entity.enums.PriceType;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSnapshotResponse(
    String orderId,
    String clientOrderId,
    String symbol,
    OrderSide side,
    long qty,
    long filledQty,
    long remainQty,
    BigDecimal avgPrice,
    BigDecimal limitPrice,
    PriceType priceType,
    ExchangeType exchange,
    OrderStatus status,
    String reason,
    Instant orderTime
) {
}

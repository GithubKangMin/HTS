package com.stockhts.backend.dto.account;

import com.stockhts.backend.entity.enums.ExchangeType;

public record PositionSnapshotResponse(
    String symbol,
    String name,
    ExchangeType exchange,
    long qty,
    long tradableQty,
    double avgCost,
    double pnl,
    double pnlRate
) {
}

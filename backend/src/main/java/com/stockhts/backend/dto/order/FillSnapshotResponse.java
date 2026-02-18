package com.stockhts.backend.dto.order;

import java.math.BigDecimal;
import java.time.Instant;

public record FillSnapshotResponse(
    String orderId,
    String symbol,
    long fillQty,
    BigDecimal fillPrice,
    Instant fillTime
) {
}

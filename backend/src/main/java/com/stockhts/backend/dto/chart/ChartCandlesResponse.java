package com.stockhts.backend.dto.chart;

import com.stockhts.backend.entity.enums.ExchangeType;

import java.util.List;

public record ChartCandlesResponse(
    int returnCode,
    String returnMsg,
    String symbol,
    ExchangeType exchange,
    String interval,
    List<CandleItemResponse> candles,
    ChartMetaResponse meta
) {
}

package com.stockhts.backend.dto.chart;

public record ChartMetaResponse(
    String name,
    Double lastPrice,
    Double prevClose,
    Double change,
    Double changeRate,
    Double turnover,
    String currency,
    String marketState,
    Boolean hasMore,
    String nextKey
) {
}

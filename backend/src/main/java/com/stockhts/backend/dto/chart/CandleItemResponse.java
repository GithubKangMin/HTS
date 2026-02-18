package com.stockhts.backend.dto.chart;

public record CandleItemResponse(
    long time,
    double open,
    double high,
    double low,
    double close,
    long volume
) {
}

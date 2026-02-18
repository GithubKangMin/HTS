package com.stockhts.backend.controller;

import com.stockhts.backend.dto.chart.CandleInterval;
import com.stockhts.backend.dto.chart.ChartCandlesResponse;
import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.exception.ApiException;
import com.stockhts.backend.service.ChartService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/chart")
public class ChartController {

    private final ChartService chartService;

    public ChartController(ChartService chartService) {
        this.chartService = chartService;
    }

    @GetMapping("/candles")
    public ChartCandlesResponse candles(
        @RequestParam String symbol,
        @RequestParam ExchangeType exchange,
        @RequestParam(defaultValue = "1m") String interval,
        @RequestParam(defaultValue = "200") @Min(10) @Max(500) int limit
    ) {
        try {
            CandleInterval parsed = CandleInterval.fromWire(interval);
            return chartService.candles(symbol, exchange, parsed, limit);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(1517, "지원하지 않는 차트 주기입니다: " + interval);
        }
    }
}

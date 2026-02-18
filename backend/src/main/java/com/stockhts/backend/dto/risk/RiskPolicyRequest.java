package com.stockhts.backend.dto.risk;

import jakarta.validation.constraints.Min;

public record RiskPolicyRequest(
    @Min(1000) double maxOrderAmount,
    @Min(0) double maxDailyLossPct,
    @Min(0) double maxPositionPct,
    boolean requireConfirm,
    boolean killSwitch
) {
}

package com.stockhts.backend.dto.risk;

public record RiskPolicyResponse(
    int returnCode,
    String returnMsg,
    double maxOrderAmount,
    double maxDailyLossPct,
    double maxPositionPct,
    boolean requireConfirm,
    boolean killSwitch
) {
}

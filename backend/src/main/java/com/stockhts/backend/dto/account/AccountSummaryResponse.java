package com.stockhts.backend.dto.account;

public record AccountSummaryResponse(
    int returnCode,
    String returnMsg,
    double cash,
    double totalAsset,
    double totalPnl,
    double totalPnlRate
) {
}

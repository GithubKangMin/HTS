package com.stockhts.backend.dto.session;

public record TokenIssueResponse(
    int returnCode,
    String returnMsg,
    String token,
    String tokenType,
    String expiresAt,
    boolean mockInvestment
) {
}

package com.stockhts.backend.dto.session;

public record TokenIssueRequest(
    TokenIssueMode mode,
    String appKey,
    String secretKey,
    boolean mockInvestment
) {

    public TokenIssueMode safeMode() {
        return mode == null ? TokenIssueMode.MANUAL : mode;
    }
}

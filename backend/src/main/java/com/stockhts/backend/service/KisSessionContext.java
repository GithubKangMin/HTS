package com.stockhts.backend.service;

public record KisSessionContext(
    String accessToken,
    String appKey,
    String secretKey,
    boolean mockInvestment
) {
}

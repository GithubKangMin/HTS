package com.stockhts.backend.service;

import com.stockhts.backend.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class KisTradingConfig {

    private final String accountNo;
    private final String accountProductCode;
    private final String overseasBalanceTargets;
    private final String htsId;

    public KisTradingConfig(
        @Value("${kis.trading.account-no:}") String accountNo,
        @Value("${kis.trading.account-product-code:01}") String accountProductCode,
        @Value("${kis.trading.overseas-balance-targets:NASD:USD,SEHK:HKD,SHAA:CNY,SZAA:CNY,TKSE:JPY,HASE:VND,VNSE:VND}") String overseasBalanceTargets,
        @Value("${kis.trading.hts-id:}") String htsId
    ) {
        this.accountNo = accountNo == null ? "" : accountNo.trim();
        this.accountProductCode = accountProductCode == null || accountProductCode.isBlank()
            ? "01"
            : accountProductCode.trim();
        this.overseasBalanceTargets = overseasBalanceTargets == null ? "" : overseasBalanceTargets;
        this.htsId = htsId == null ? "" : htsId.trim();
    }

    public String accountNo() {
        if (accountNo.isBlank()) {
            throw new ApiException(1511, "계좌번호가 설정되지 않았습니다. KIS_TRADING_ACCOUNT_NO를 설정하세요.");
        }
        return accountNo;
    }

    public String accountProductCode() {
        return accountProductCode;
    }

    public List<OverseasTarget> overseasTargets() {
        List<OverseasTarget> targets = new ArrayList<>();
        for (String raw : overseasBalanceTargets.split(",")) {
            String item = raw.trim();
            if (item.isBlank()) {
                continue;
            }
            String[] parts = item.split(":");
            if (parts.length != 2) {
                continue;
            }
            String exchange = parts[0].trim().toUpperCase();
            String currency = parts[1].trim().toUpperCase();
            if (!exchange.isBlank() && !currency.isBlank()) {
                targets.add(new OverseasTarget(exchange, currency));
            }
        }

        if (targets.isEmpty()) {
            targets.add(new OverseasTarget("NASD", "USD"));
        }
        return targets;
    }

    public String htsId() {
        return htsId;
    }

    public boolean hasHtsId() {
        return !htsId.isBlank();
    }

    public record OverseasTarget(String exchangeCode, String currencyCode) {
    }
}

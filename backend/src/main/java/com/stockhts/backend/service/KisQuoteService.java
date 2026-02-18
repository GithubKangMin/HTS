package com.stockhts.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockhts.backend.entity.enums.ExchangeType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class KisQuoteService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final KisApiClient kisApiClient;

    public KisQuoteService(KisApiClient kisApiClient) {
        this.kisApiClient = kisApiClient;
    }

    public QuoteSnapshot fetchQuote(KisSessionContext session, String symbol, ExchangeType exchange) {
        if (KisApiMapping.isDomesticStock(exchange)) {
            return fetchDomesticQuote(session, symbol, exchange);
        }
        if (KisApiMapping.isBond(exchange)) {
            return fetchBondQuote(session, symbol, exchange);
        }
        return fetchOverseasQuote(session, symbol, exchange);
    }

    private QuoteSnapshot fetchDomesticQuote(KisSessionContext session, String symbol, ExchangeType exchange) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("FID_COND_MRKT_DIV_CODE", KisApiMapping.toDomesticMarketDivCode(exchange));
        query.put("FID_INPUT_ISCD", symbol);

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_INQUIRE_PRICE,
            KisApiMapping.domesticQuoteTrId(),
            query,
            true
        );

        JsonNode output = firstNode(json.get("output"));
        BigDecimal price = decimalValue(output, "stck_prpr", "stck_prpr2", "prpr");
        BigDecimal change = decimalValue(output, "prdy_vrss");
        long volume = longValue(output, "acml_vol", "tvol");
        Instant tickTime = parseTickTime(text(output, "stck_cntg_hour"), null);

        return new QuoteSnapshot(symbol, exchange, price, change, volume, tickTime);
    }

    private QuoteSnapshot fetchOverseasQuote(KisSessionContext session, String symbol, ExchangeType exchange) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("AUTH", "");
        query.put("EXCD", KisApiMapping.toOverseasPriceExchangeCode(exchange));
        query.put("SYMB", symbol);

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.OVERSEAS_PRICE,
            KisApiMapping.overseasQuoteTrId(),
            query,
            true
        );

        JsonNode output = firstNode(json.get("output"));
        BigDecimal price = decimalValue(output, "last", "ovrs_nmix_prpr", "stck_prpr");
        BigDecimal change = decimalValue(output, "diff", "prdy_vrss");
        long volume = longValue(output, "tvol", "acml_vol");
        Instant tickTime = parseTickTime(text(output, "xhms", "khms"), text(output, "xymd", "kymd"));

        return new QuoteSnapshot(symbol, exchange, price, change, volume, tickTime);
    }

    private QuoteSnapshot fetchBondQuote(KisSessionContext session, String symbol, ExchangeType exchange) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("FID_COND_MRKT_DIV_CODE", "B");
        query.put("FID_INPUT_ISCD", symbol);

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.BOND_INQUIRE_PRICE,
            KisApiMapping.bondQuoteTrId(),
            query,
            false
        );

        JsonNode output = firstNode(json.get("output"));
        BigDecimal price = decimalValue(output, "bond_prpr", "stck_prpr", "last");
        BigDecimal change = decimalValue(output, "bond_prdy_vrss", "prdy_vrss");
        long volume = longValue(output, "acml_vol", "tvol");
        Instant tickTime = parseTickTime(text(output, "stck_cntg_hour", "bond_cntg_hour"), null);

        return new QuoteSnapshot(symbol, exchange, price, change, volume, tickTime);
    }

    private Instant parseTickTime(String hhmmss, String yyyymmdd) {
        String timeRaw = hhmmss == null ? "" : hhmmss.trim();
        if (!timeRaw.isBlank()) {
            String normalizedTime = normalizeTime(timeRaw);
            try {
                LocalTime time = LocalTime.parse(normalizedTime, DateTimeFormatter.ofPattern("HHmmss"));
                LocalDate date = LocalDate.now(KST);
                if (yyyymmdd != null && yyyymmdd.length() == 8) {
                    date = LocalDate.parse(yyyymmdd, DateTimeFormatter.BASIC_ISO_DATE);
                }
                return LocalDateTime.of(date, time).atZone(KST).toInstant();
            } catch (DateTimeParseException ignored) {
                // fall through to now
            }
        }
        return Instant.now();
    }

    private String normalizeTime(String value) {
        String digits = value.replaceAll("[^0-9]", "");
        if (digits.length() >= 6) {
            return digits.substring(0, 6);
        }
        return String.format("%-6s", digits).replace(' ', '0');
    }

    private JsonNode firstNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isArray()) {
            return node.isEmpty() ? null : node.get(0);
        }
        return node;
    }

    private String text(JsonNode node, String... keys) {
        if (node == null || keys == null) {
            return "";
        }
        for (String key : keys) {
            if (key == null || key.isBlank()) {
                continue;
            }
            JsonNode value = node.get(key);
            if (value != null && !value.isNull()) {
                String out = value.asText("").trim();
                if (!out.isBlank()) {
                    return out;
                }
            }
        }
        return "";
    }

    private long longValue(JsonNode node, String... keys) {
        String value = text(node, keys);
        if (value.isBlank()) {
            return 0L;
        }
        String normalized = value.replaceAll("[^0-9-]", "");
        if (normalized.isBlank() || "-".equals(normalized)) {
            return 0L;
        }
        try {
            return Long.parseLong(normalized);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private BigDecimal decimalValue(JsonNode node, String... keys) {
        String value = text(node, keys);
        if (value.isBlank()) {
            return BigDecimal.ZERO;
        }
        String normalized = value.replaceAll("[^0-9.-]", "");
        if (normalized.isBlank() || "-".equals(normalized) || ".".equals(normalized)) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(normalized).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    public record QuoteSnapshot(
        String symbol,
        ExchangeType exchange,
        BigDecimal price,
        BigDecimal change,
        long volume,
        Instant tickTime
    ) {
    }
}

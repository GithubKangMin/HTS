package com.stockhts.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockhts.backend.dto.chart.CandleInterval;
import com.stockhts.backend.dto.chart.CandleItemResponse;
import com.stockhts.backend.dto.chart.ChartCandlesResponse;
import com.stockhts.backend.dto.chart.ChartMetaResponse;
import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.exception.ApiException;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ChartService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HHmmss");

    private final SessionService sessionService;
    private final KisApiClient kisApiClient;

    public ChartService(SessionService sessionService, KisApiClient kisApiClient) {
        this.sessionService = sessionService;
        this.kisApiClient = kisApiClient;
    }

    public ChartCandlesResponse candles(String symbol, ExchangeType exchange, CandleInterval interval, int limit) {
        if (symbol == null || symbol.isBlank()) {
            throw new ApiException(1517, "종목코드를 입력하세요.");
        }
        if (exchange == null) {
            throw new ApiException(1517, "거래소를 선택하세요.");
        }

        String normalizedSymbol = normalizeSymbol(symbol, exchange);
        int safeLimit = Math.max(10, Math.min(limit, 500));
        KisSessionContext session = sessionService.requireSessionContext();

        FetchResult fetched = fetchSourceCandles(session, normalizedSymbol, exchange, interval, safeLimit);
        List<Candle> shaped = shapeByInterval(fetched.sourceCandles(), interval);
        List<Candle> clipped = limitTail(shaped, safeLimit);
        List<CandleItemResponse> payload = clipped.stream().map(this::toResponse).toList();
        ChartMetaResponse meta = completeMeta(fetched.meta(), clipped, normalizedSymbol, exchange);

        return new ChartCandlesResponse(
            0,
            "OK",
            normalizedSymbol,
            exchange,
            interval.wire(),
            payload,
            meta
        );
    }

    private FetchResult fetchSourceCandles(
        KisSessionContext session,
        String symbol,
        ExchangeType exchange,
        CandleInterval interval,
        int limit
    ) {
        if (KisApiMapping.isDomesticStock(exchange)) {
            if (interval.isMinuteBased()) {
                FetchResult intraday = fetchDomesticIntraday(session, symbol, exchange);
                if (!intraday.sourceCandles().isEmpty()) {
                    return intraday;
                }
                return fetchDomesticDaily(session, symbol, exchange, CandleInterval.D1);
            }
            return fetchDomesticDaily(session, symbol, exchange, interval);
        }

        if (KisApiMapping.isBond(exchange)) {
            if (interval.isMinuteBased()) {
                throw new ApiException(1517, "장내채권 분봉 조회는 지원되지 않습니다.");
            }
            return fetchBondDaily(session, symbol);
        }

        if (interval.isMinuteBased()) {
            FetchResult intraday = fetchOverseasIntraday(session, symbol, exchange, interval, limit);
            if (!intraday.sourceCandles().isEmpty()) {
                return intraday;
            }
            return fetchOverseasDaily(session, symbol, exchange);
        }
        return fetchOverseasDaily(session, symbol, exchange);
    }

    private String normalizeSymbol(String symbol, ExchangeType exchange) {
        String normalized = symbol.trim().toUpperCase(Locale.ROOT);
        if (exchange == ExchangeType.HKEX && normalized.chars().allMatch(Character::isDigit) && normalized.length() < 5) {
            return "0".repeat(5 - normalized.length()) + normalized;
        }
        return normalized;
    }

    private FetchResult fetchDomesticIntraday(KisSessionContext session, String symbol, ExchangeType exchange) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("FID_COND_MRKT_DIV_CODE", KisApiMapping.toDomesticMarketDivCode(exchange));
        query.put("FID_INPUT_ISCD", symbol);
        query.put("FID_INPUT_HOUR_1", LocalTime.now(KST).format(TIME_FORMAT));
        query.put("FID_PW_DATA_INCU_YN", "Y");
        query.put("FID_ETC_CLS_CODE", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_INQUIRE_TIME_ITEMCHARTPRICE,
            KisApiMapping.domesticTimeItemChartTrId(),
            query,
            true
        );

        List<Candle> candles = extractDomesticIntradayCandles(json.get("output2"));
        ChartMetaResponse meta = new ChartMetaResponse(
            text(json.get("output1"), "hts_kor_isnm"),
            decimalAsDouble(json.get("output1"), "stck_prpr"),
            decimalAsDouble(json.get("output1"), "stck_prdy_clpr"),
            decimalAsDouble(json.get("output1"), "prdy_vrss"),
            decimalAsDouble(json.get("output1"), "prdy_ctrt"),
            decimalAsDouble(json.get("output1"), "acml_tr_pbmn"),
            "KRW",
            text(json.get("output1"), "new_mkop_cls_code", "mkop_cls_code"),
            null,
            null
        );
        return new FetchResult(candles, meta);
    }

    private List<Candle> extractDomesticIntradayCandles(JsonNode rows) {
        List<Candle> candles = new ArrayList<>();
        if (rows != null && rows.isArray()) {
            for (JsonNode row : rows) {
                Instant time = parseDateTime(text(row, "stck_bsop_date"), text(row, "stck_cntg_hour"));
                if (time == null) {
                    continue;
                }
                candles.add(createCandle(
                    time,
                    decimalValue(row, "stck_oprc"),
                    decimalValue(row, "stck_hgpr"),
                    decimalValue(row, "stck_lwpr"),
                    decimalValue(row, "stck_prpr", "stck_clpr"),
                    longValue(row, "cntg_vol", "acml_vol")
                ));
            }
        }
        candles.sort(Comparator.comparing(Candle::time));
        return candles;
    }

    private FetchResult fetchDomesticDaily(KisSessionContext session, String symbol, ExchangeType exchange, CandleInterval interval) {
        LocalDate end = LocalDate.now(KST);
        LocalDate start = end.minusDays(1500);
        String period = switch (interval) {
            case D1 -> "D";
            case W1 -> "W";
            case MO1 -> "M";
            default -> "D";
        };

        Map<String, String> query = new LinkedHashMap<>();
        query.put("FID_COND_MRKT_DIV_CODE", KisApiMapping.toDomesticMarketDivCode(exchange));
        query.put("FID_INPUT_ISCD", symbol);
        query.put("FID_INPUT_DATE_1", start.format(DATE_FORMAT));
        query.put("FID_INPUT_DATE_2", end.format(DATE_FORMAT));
        query.put("FID_PERIOD_DIV_CODE", period);
        query.put("FID_ORG_ADJ_PRC", "0");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_INQUIRE_DAILY_ITEMCHARTPRICE,
            KisApiMapping.domesticDailyItemChartTrId(),
            query,
            true
        );

        List<Candle> candles = new ArrayList<>();
        JsonNode rows = json.get("output2");
        if (rows != null && rows.isArray()) {
            for (JsonNode row : rows) {
                Instant time = parseDateTime(text(row, "stck_bsop_date"), null);
                if (time == null) {
                    continue;
                }
                candles.add(createCandle(
                    time,
                    decimalValue(row, "stck_oprc"),
                    decimalValue(row, "stck_hgpr"),
                    decimalValue(row, "stck_lwpr"),
                    decimalValue(row, "stck_clpr", "stck_prpr"),
                    longValue(row, "acml_vol")
                ));
            }
        }
        candles.sort(Comparator.comparing(Candle::time));

        ChartMetaResponse meta = new ChartMetaResponse(
            text(json.get("output1"), "hts_kor_isnm"),
            decimalAsDouble(json.get("output1"), "stck_prpr"),
            decimalAsDouble(json.get("output1"), "stck_prdy_clpr"),
            decimalAsDouble(json.get("output1"), "prdy_vrss"),
            decimalAsDouble(json.get("output1"), "prdy_ctrt"),
            decimalAsDouble(json.get("output1"), "acml_tr_pbmn"),
            "KRW",
            text(json.get("output1"), "new_mkop_cls_code", "mkop_cls_code"),
            null,
            null
        );
        return new FetchResult(candles, meta);
    }

    private FetchResult fetchOverseasIntraday(
        KisSessionContext session,
        String symbol,
        ExchangeType exchange,
        CandleInterval interval,
        int limit
    ) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("AUTH", "");
        query.put("EXCD", KisApiMapping.toOverseasPriceExchangeCode(exchange));
        query.put("SYMB", symbol);
        query.put("NMIN", String.valueOf(interval.minuteSpan()));
        query.put("PINC", "1");
        query.put("NEXT", "");
        query.put("NREC", String.valueOf(Math.min(Math.max(limit, 30), 120)));
        query.put("FILL", "");
        query.put("KEYB", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.OVERSEAS_INQUIRE_TIME_ITEMCHARTPRICE,
            KisApiMapping.overseasTimeItemChartTrId(),
            query,
            false
        );

        List<Candle> candles = new ArrayList<>();
        JsonNode rows = json.get("output2");
        if (rows != null && rows.isArray()) {
            for (JsonNode row : rows) {
                Instant time = parseDateTime(text(row, "xymd"), text(row, "xhms"));
                if (time == null) {
                    continue;
                }
                candles.add(createCandle(
                    time,
                    decimalValue(row, "open"),
                    decimalValue(row, "high"),
                    decimalValue(row, "low"),
                    decimalValue(row, "last", "clos", "ovrs_nmix_prpr"),
                    longValue(row, "tvol", "pvol", "acml_vol")
                ));
            }
        }
        candles.sort(Comparator.comparing(Candle::time));

        JsonNode output1 = json.get("output1");
        String more = text(output1, "more");
        ChartMetaResponse meta = new ChartMetaResponse(
            text(output1, "e_hname", "hts_kor_isnm"),
            decimalAsDouble(output1, "last", "ovrs_nmix_prpr"),
            decimalAsDouble(output1, "base", "ovrs_nmix_prdy_clpr"),
            decimalAsDouble(output1, "diff", "prdy_vrss"),
            decimalAsDouble(output1, "rate", "prdy_ctrt"),
            decimalAsDouble(output1, "tamt", "acml_tr_pbmn"),
            text(output1, "curr"),
            text(output1, "zdiv"),
            "1".equals(more) || "Y".equalsIgnoreCase(more),
            text(output1, "next", "keyb")
        );
        return new FetchResult(candles, meta);
    }

    private FetchResult fetchOverseasDaily(KisSessionContext session, String symbol, ExchangeType exchange) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("AUTH", "");
        query.put("EXCD", KisApiMapping.toOverseasPriceExchangeCode(exchange));
        query.put("SYMB", symbol);
        query.put("GUBN", "0");
        query.put("BYMD", "");
        query.put("MODP", "0");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.OVERSEAS_DAILY_PRICE,
            KisApiMapping.overseasDailyPriceTrId(),
            query,
            true
        );

        List<Candle> candles = new ArrayList<>();
        JsonNode rows = json.get("output2");
        JsonNode latest = rows != null && rows.isArray() && !rows.isEmpty() ? rows.get(0) : null;
        if (rows != null && rows.isArray()) {
            for (JsonNode row : rows) {
                Instant time = parseDateTime(text(row, "xymd"), null);
                if (time == null) {
                    continue;
                }
                candles.add(createCandle(
                    time,
                    decimalValue(row, "open"),
                    decimalValue(row, "high"),
                    decimalValue(row, "low"),
                    decimalValue(row, "clos", "last", "ovrs_nmix_prpr"),
                    longValue(row, "tvol", "pvol", "acml_vol")
                ));
            }
        }
        candles.sort(Comparator.comparing(Candle::time));

        Double last = decimalAsDouble(latest, "clos", "last", "ovrs_nmix_prpr");
        Double change = decimalAsDouble(latest, "diff", "prdy_vrss");
        Double prevClose = null;
        if (last != null && change != null) {
            prevClose = last - change;
        }
        ChartMetaResponse meta = new ChartMetaResponse(
            text(json.get("output1"), "e_hname", "hts_kor_isnm"),
            last,
            prevClose,
            change,
            decimalAsDouble(latest, "rate", "prdy_ctrt"),
            decimalAsDouble(latest, "tamt", "acml_tr_pbmn"),
            text(json.get("output1"), "curr"),
            null,
            null,
            null
        );
        return new FetchResult(candles, meta);
    }

    private FetchResult fetchBondDaily(KisSessionContext session, String symbol) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("FID_COND_MRKT_DIV_CODE", "B");
        query.put("FID_INPUT_ISCD", symbol);

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.BOND_INQUIRE_DAILY_ITEMCHARTPRICE,
            KisApiMapping.bondDailyItemChartTrId(),
            query,
            false
        );

        List<Candle> candles = new ArrayList<>();
        JsonNode rows = json.get("output");
        JsonNode latest = rows != null && rows.isArray() && !rows.isEmpty() ? rows.get(0) : null;
        if (rows != null && rows.isArray()) {
            for (JsonNode row : rows) {
                Instant time = parseDateTime(text(row, "stck_bsop_date"), null);
                if (time == null) {
                    continue;
                }
                candles.add(createCandle(
                    time,
                    decimalValue(row, "bond_oprc"),
                    decimalValue(row, "bond_hgpr"),
                    decimalValue(row, "bond_lwpr"),
                    decimalValue(row, "bond_prpr"),
                    longValue(row, "acml_vol")
                ));
            }
        }
        candles.sort(Comparator.comparing(Candle::time));

        Double last = decimalAsDouble(latest, "bond_prpr");
        Double change = decimalAsDouble(latest, "bond_prdy_vrss");
        Double prevClose = null;
        if (last != null && change != null) {
            prevClose = last - change;
        }
        ChartMetaResponse meta = new ChartMetaResponse(
            text(latest, "hts_kor_isnm"),
            last,
            prevClose,
            change,
            decimalAsDouble(latest, "prdy_ctrt"),
            null,
            "KRW",
            null,
            null,
            null
        );
        return new FetchResult(candles, meta);
    }

    private List<Candle> shapeByInterval(List<Candle> source, CandleInterval interval) {
        if (source.isEmpty()) {
            return source;
        }
        return switch (interval) {
            case M1, D1 -> source;
            case M5, M15 -> aggregateMinutes(source, interval.minuteSpan());
            case W1 -> aggregateByCalendar(source, true);
            case MO1 -> aggregateByCalendar(source, false);
        };
    }

    private List<Candle> aggregateMinutes(List<Candle> source, int minuteSpan) {
        long bucketSeconds = minuteSpan * 60L;
        Map<Long, CandleAccumulator> buckets = new LinkedHashMap<>();
        for (Candle candle : source) {
            long epoch = candle.time().getEpochSecond();
            long key = (epoch / bucketSeconds) * bucketSeconds;
            mergeBucket(buckets, key, candle);
        }
        return bucketsToList(buckets);
    }

    private List<Candle> aggregateByCalendar(List<Candle> source, boolean weekly) {
        Map<Long, CandleAccumulator> buckets = new LinkedHashMap<>();
        for (Candle candle : source) {
            LocalDate date = candle.time().atZone(KST).toLocalDate();
            LocalDate bucketDate;
            if (weekly) {
                int dayShift = date.getDayOfWeek().getValue() - 1;
                bucketDate = date.minusDays(dayShift);
            } else {
                bucketDate = date.withDayOfMonth(1);
            }
            long key = bucketDate.atStartOfDay(KST).toEpochSecond();
            mergeBucket(buckets, key, candle);
        }
        return bucketsToList(buckets);
    }

    private void mergeBucket(Map<Long, CandleAccumulator> buckets, long bucketEpochSec, Candle candle) {
        CandleAccumulator acc = buckets.get(bucketEpochSec);
        if (acc == null) {
            buckets.put(bucketEpochSec, CandleAccumulator.from(bucketEpochSec, candle));
            return;
        }
        acc.merge(candle);
    }

    private List<Candle> bucketsToList(Map<Long, CandleAccumulator> buckets) {
        List<Candle> out = new ArrayList<>(buckets.size());
        for (CandleAccumulator acc : buckets.values()) {
            out.add(acc.toCandle());
        }
        return out;
    }

    private List<Candle> limitTail(List<Candle> source, int limit) {
        if (source.size() <= limit) {
            return source;
        }
        return source.subList(source.size() - limit, source.size());
    }

    private ChartMetaResponse completeMeta(
        ChartMetaResponse raw,
        List<Candle> candles,
        String fallbackName,
        ExchangeType exchange
    ) {
        Double rawLast = raw == null ? null : raw.lastPrice();
        Double rawPrev = raw == null ? null : raw.prevClose();
        Double rawChange = raw == null ? null : raw.change();
        Double rawRate = raw == null ? null : raw.changeRate();

        Double latestClose = candles.isEmpty() ? null : candles.get(candles.size() - 1).close().doubleValue();
        Double prevCloseFromCandles = candles.size() >= 2 ? candles.get(candles.size() - 2).close().doubleValue() : null;

        Double last = rawLast != null ? rawLast : latestClose;
        Double prev = rawPrev;
        if (prev == null) {
            if (last != null && rawChange != null) {
                prev = last - rawChange;
            } else {
                prev = prevCloseFromCandles;
            }
        }

        Double change = rawChange;
        if (change == null && last != null && prev != null) {
            change = last - prev;
        }

        Double rate = rawRate;
        if (rate == null && change != null && prev != null && Math.abs(prev) > 1e-9) {
            rate = (change / prev) * 100d;
        }

        Double turnover = raw == null ? null : raw.turnover();
        if (turnover == null) {
            turnover = estimateTurnover(candles);
        }

        String name = raw == null ? null : raw.name();
        if (name == null || name.isBlank()) {
            name = fallbackName;
        }

        String currency = raw == null ? null : raw.currency();
        if (currency == null || currency.isBlank()) {
            currency = (KisApiMapping.isDomesticStock(exchange) || KisApiMapping.isBond(exchange)) ? "KRW" : null;
        }

        return new ChartMetaResponse(
            name,
            last,
            prev,
            change,
            rate,
            turnover,
            currency,
            raw == null ? null : raw.marketState(),
            raw == null ? null : raw.hasMore(),
            raw == null ? null : raw.nextKey()
        );
    }

    private Double estimateTurnover(List<Candle> candles) {
        if (candles.isEmpty()) {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (Candle candle : candles) {
            sum = sum.add(candle.close().multiply(BigDecimal.valueOf(Math.max(0L, candle.volume()))));
        }
        return sum.setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private Candle createCandle(
        Instant time,
        BigDecimal openRaw,
        BigDecimal highRaw,
        BigDecimal lowRaw,
        BigDecimal closeRaw,
        long volume
    ) {
        BigDecimal close = closeRaw.compareTo(BigDecimal.ZERO) > 0 ? closeRaw : BigDecimal.ZERO;
        BigDecimal open = openRaw.compareTo(BigDecimal.ZERO) > 0 ? openRaw : close;
        BigDecimal high = highRaw.compareTo(BigDecimal.ZERO) > 0 ? highRaw : max(open, close);
        BigDecimal low = lowRaw.compareTo(BigDecimal.ZERO) > 0 ? lowRaw : min(open, close);

        BigDecimal top = max(max(open, close), high);
        BigDecimal bottom = min(min(open, close), low);
        return new Candle(time, open, top, bottom, close, Math.max(0L, volume));
    }

    private CandleItemResponse toResponse(Candle candle) {
        return new CandleItemResponse(
            candle.time().getEpochSecond(),
            candle.open().doubleValue(),
            candle.high().doubleValue(),
            candle.low().doubleValue(),
            candle.close().doubleValue(),
            candle.volume()
        );
    }

    private Instant parseDateTime(String yyyymmdd, String hhmmss) {
        String dateRaw = yyyymmdd == null ? "" : yyyymmdd.trim();
        if (dateRaw.length() != 8) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(dateRaw, DATE_FORMAT);
            LocalTime time = LocalTime.MIDNIGHT;
            if (hhmmss != null && !hhmmss.isBlank()) {
                String digits = hhmmss.replaceAll("[^0-9]", "");
                if (digits.length() >= 6) {
                    digits = digits.substring(0, 6);
                    time = LocalTime.parse(digits, TIME_FORMAT);
                }
            }
            return LocalDateTime.of(date, time).atZone(KST).toInstant();
        } catch (DateTimeParseException ignored) {
            return null;
        }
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

    private Double decimalAsDouble(JsonNode node, String... keys) {
        String value = text(node, keys);
        if (value.isBlank()) {
            return null;
        }
        String normalized = value.replaceAll("[^0-9.-]", "");
        if (normalized.isBlank() || "-".equals(normalized) || ".".equals(normalized)) {
            return null;
        }
        try {
            return new BigDecimal(normalized).setScale(6, RoundingMode.HALF_UP).doubleValue();
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private BigDecimal max(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    private BigDecimal min(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private record FetchResult(List<Candle> sourceCandles, ChartMetaResponse meta) {
    }

    private record Candle(
        Instant time,
        BigDecimal open,
        BigDecimal high,
        BigDecimal low,
        BigDecimal close,
        long volume
    ) {
    }

    private static final class CandleAccumulator {
        private final long bucketEpochSec;
        private BigDecimal open;
        private BigDecimal high;
        private BigDecimal low;
        private BigDecimal close;
        private long volume;

        private CandleAccumulator(long bucketEpochSec, Candle seed) {
            this.bucketEpochSec = bucketEpochSec;
            this.open = seed.open();
            this.high = seed.high();
            this.low = seed.low();
            this.close = seed.close();
            this.volume = seed.volume();
        }

        static CandleAccumulator from(long bucketEpochSec, Candle seed) {
            return new CandleAccumulator(bucketEpochSec, seed);
        }

        void merge(Candle candle) {
            if (candle.high().compareTo(high) > 0) {
                high = candle.high();
            }
            if (candle.low().compareTo(low) < 0) {
                low = candle.low();
            }
            close = candle.close();
            volume += candle.volume();
        }

        Candle toCandle() {
            return new Candle(
                Instant.ofEpochSecond(bucketEpochSec),
                open,
                high,
                low,
                close,
                volume
            );
        }
    }
}

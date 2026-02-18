package com.stockhts.backend.service;

import com.stockhts.backend.dto.symbol.SymbolSearchItemResponse;
import com.stockhts.backend.entity.enums.ExchangeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

@Service
public class SymbolCatalogService {

    private static final Logger log = LoggerFactory.getLogger(SymbolCatalogService.class);
    private static final Charset CP949 = Charset.forName("MS949");

    private final Path symbolMasterDir;
    private final AtomicBoolean loaded = new AtomicBoolean(false);
    private volatile List<SymbolRow> catalog = List.of();

    public SymbolCatalogService(
        @Value("${kis.symbol-master-dir:${user.home}/Project/koreaInvestHTS/apiInfo}") String symbolMasterDir
    ) {
        this.symbolMasterDir = Paths.get(symbolMasterDir).toAbsolutePath().normalize();
    }

    public List<SymbolSearchItemResponse> search(String query, String assetClass, int limit) {
        ensureLoaded();

        String q = query == null ? "" : query.trim();
        String queryLower = q.toLowerCase(Locale.ROOT);
        String queryUpper = q.toUpperCase(Locale.ROOT);
        int safeLimit = Math.max(1, Math.min(limit, 200));

        Stream<SymbolRow> stream = catalog.stream()
            .filter(row -> matchesAsset(row.assetClass(), assetClass));

        if (!queryLower.isBlank()) {
            stream = stream.filter(row -> row.symbol().contains(queryUpper) || row.nameLower().contains(queryLower));
        }

        return stream
            .sorted(Comparator
                .comparingInt((SymbolRow row) -> rank(row, queryUpper, queryLower))
                .thenComparing(SymbolRow::assetClass)
                .thenComparing((SymbolRow row) -> row.exchange().name())
                .thenComparing(SymbolRow::symbol))
            .limit(safeLimit)
            .map(row -> new SymbolSearchItemResponse(
                row.symbol(),
                row.name(),
                row.exchange(),
                row.assetClass()
            ))
            .toList();
    }

    private int rank(SymbolRow row, String queryUpper, String queryLower) {
        if (queryLower.isBlank()) {
            return 3;
        }
        if (row.symbol().equals(queryUpper)) {
            return 0;
        }
        if (row.symbol().startsWith(queryUpper)) {
            return 1;
        }
        if (row.nameLower().startsWith(queryLower)) {
            return 2;
        }
        return 3;
    }

    private boolean matchesAsset(String rowAssetClass, String filter) {
        if (filter == null || filter.isBlank()) {
            return true;
        }
        return rowAssetClass.equalsIgnoreCase(filter.trim());
    }

    private void ensureLoaded() {
        if (loaded.get()) {
            return;
        }
        synchronized (this) {
            if (loaded.get()) {
                return;
            }
            catalog = loadCatalog();
            loaded.set(true);
            log.info("Symbol catalog loaded: {} rows ({})", catalog.size(), symbolMasterDir);
        }
    }

    private List<SymbolRow> loadCatalog() {
        Map<String, SymbolRow> dedup = new LinkedHashMap<>();

        // Domestic stock masters
        parseDomesticMst(dedup, "kospi_code.mst", ExchangeType.KRX, 228);
        parseDomesticMst(dedup, "kosdaq_code.mst", ExchangeType.KRX, 222);
        parseDomesticMst(dedup, "nxt_kospi_code.mst", ExchangeType.NXT, 228);
        parseDomesticMst(dedup, "nxt_kosdaq_code.mst", ExchangeType.NXT, 222);

        // Overseas stock masters
        parseOverseasCod(dedup, "NASMST.COD");
        parseOverseasCod(dedup, "NYSMST.COD");
        parseOverseasCod(dedup, "AMSMST.COD");
        parseOverseasCod(dedup, "HKSMST.COD");
        parseOverseasCod(dedup, "SHSMST.COD");
        parseOverseasCod(dedup, "SZSMST.COD");
        parseOverseasCod(dedup, "TSEMST.COD");
        parseOverseasCod(dedup, "HNXMST.COD");
        parseOverseasCod(dedup, "HSXMST.COD");

        // Bond master
        parseBondMst(dedup, "bond_code.mst");

        if (dedup.isEmpty()) {
            return fallbackCatalog();
        }
        return List.copyOf(dedup.values());
    }

    private List<SymbolRow> fallbackCatalog() {
        List<SymbolRow> rows = new ArrayList<>();
        rows.add(row("005930", "삼성전자", ExchangeType.KRX, "DOMESTIC_STOCK"));
        rows.add(row("000660", "SK하이닉스", ExchangeType.KRX, "DOMESTIC_STOCK"));
        rows.add(row("035420", "NAVER", ExchangeType.KRX, "DOMESTIC_STOCK"));
        rows.add(row("AAPL", "Apple", ExchangeType.NASDAQ, "OVERSEAS_STOCK"));
        rows.add(row("MSFT", "Microsoft", ExchangeType.NASDAQ, "OVERSEAS_STOCK"));
        rows.add(row("TSLA", "Tesla", ExchangeType.NASDAQ, "OVERSEAS_STOCK"));
        rows.add(row("00700", "Tencent", ExchangeType.HKEX, "OVERSEAS_STOCK"));
        rows.add(row("KR103501GCC0", "국고채 3년", ExchangeType.BOND, "BOND"));
        rows.add(row("KR103502GCC8", "국고채 5년", ExchangeType.BOND, "BOND"));
        return rows;
    }

    private void parseDomesticMst(Map<String, SymbolRow> dedup, String fileName, ExchangeType exchange, int tailLength) {
        Path path = symbolMasterDir.resolve(fileName);
        if (!Files.exists(path)) {
            return;
        }

        try (Stream<String> lines = Files.lines(path, CP949)) {
            lines.forEach(line -> {
                if (line.length() <= 21) {
                    return;
                }
                int right = line.length() - tailLength;
                if (right <= 21) {
                    right = line.length();
                }

                String shortCode = line.substring(0, Math.min(9, line.length())).trim();
                String name = line.substring(21, right).trim();
                if (shortCode.isBlank() || name.isBlank()) {
                    return;
                }
                if (!shortCode.chars().allMatch(ch -> Character.isDigit(ch) || ch == ' ')) {
                    return;
                }

                String symbol = shortCode.toUpperCase(Locale.ROOT);
                addSymbol(dedup, row(symbol, name, exchange, "DOMESTIC_STOCK"));
            });
        } catch (IOException ex) {
            log.warn("Failed to parse domestic master {}: {}", path, ex.getMessage());
        }
    }

    private void parseOverseasCod(Map<String, SymbolRow> dedup, String fileName) {
        Path path = symbolMasterDir.resolve(fileName);
        if (!Files.exists(path)) {
            return;
        }

        try (Stream<String> lines = Files.lines(path, CP949)) {
            lines.forEach(line -> {
                String[] cols = line.split("\t", -1);
                if (cols.length < 8) {
                    return;
                }

                String exchangeCode = cols[2].trim().toUpperCase(Locale.ROOT);
                String symbol = cols[4].trim().toUpperCase(Locale.ROOT);
                String nameKo = cols[6].trim();
                String nameEn = cols[7].trim();
                String securityType = cols.length > 8 ? cols[8].trim() : "";

                if (symbol.isBlank()) {
                    return;
                }
                // 1(index) 제외, 주식/ETF 중심으로 제공
                if ("1".equals(securityType)) {
                    return;
                }

                ExchangeType exchange = KisApiMapping.fromOverseasExchangeCode(exchangeCode);
                String name = !nameKo.isBlank() ? nameKo : nameEn;
                if (name.isBlank()) {
                    name = symbol;
                }
                addSymbol(dedup, row(symbol, name, exchange, "OVERSEAS_STOCK"));
            });
        } catch (IOException ex) {
            log.warn("Failed to parse overseas master {}: {}", path, ex.getMessage());
        }
    }

    private void parseBondMst(Map<String, SymbolRow> dedup, String fileName) {
        Path path = symbolMasterDir.resolve(fileName);
        if (!Files.exists(path)) {
            return;
        }

        try (Stream<String> lines = Files.lines(path, CP949)) {
            lines.forEach(line -> {
                if (line.length() < 42) {
                    return;
                }

                String standardCode = slice(line, 4, 16);
                String name = slice(line, 16, Math.max(16, line.length() - 26));
                if (standardCode.isBlank() || name.isBlank()) {
                    return;
                }
                addSymbol(dedup, row(standardCode, name, ExchangeType.BOND, "BOND"));
            });
        } catch (IOException ex) {
            log.warn("Failed to parse bond master {}: {}", path, ex.getMessage());
        }
    }

    private String slice(String text, int from, int to) {
        int safeFrom = Math.max(0, Math.min(from, text.length()));
        int safeTo = Math.max(safeFrom, Math.min(to, text.length()));
        return text.substring(safeFrom, safeTo).trim();
    }

    private void addSymbol(Map<String, SymbolRow> dedup, SymbolRow row) {
        String key = row.exchange().name() + ":" + row.symbol();
        dedup.putIfAbsent(key, row);
    }

    private SymbolRow row(String symbol, String name, ExchangeType exchange, String assetClass) {
        String normalizedSymbol = symbol.trim().toUpperCase(Locale.ROOT);
        String normalizedName = name.trim();
        return new SymbolRow(normalizedSymbol, normalizedName, normalizedName.toLowerCase(Locale.ROOT), exchange, assetClass);
    }

    private record SymbolRow(
        String symbol,
        String name,
        String nameLower,
        ExchangeType exchange,
        String assetClass
    ) {
    }
}

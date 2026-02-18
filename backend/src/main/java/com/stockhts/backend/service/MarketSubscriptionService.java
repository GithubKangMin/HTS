package com.stockhts.backend.service;

import com.stockhts.backend.dto.market.MarketSubscriptionResponse;
import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.exception.ApiException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class MarketSubscriptionService {

    private static final int MAX_SUBSCRIPTIONS = 40;

    private final ConcurrentMap<String, MarketSubscription> subscriptions = new ConcurrentHashMap<>();

    public void subscribe(String symbol, ExchangeType exchange) {
        String normalizedSymbol = normalizeSymbol(symbol);
        String key = key(normalizedSymbol, exchange);

        if (!subscriptions.containsKey(key) && subscriptions.size() >= MAX_SUBSCRIPTIONS) {
            throw new ApiException(1700, "실시간 구독은 최대 40종목까지 가능합니다.");
        }

        subscriptions.put(key, new MarketSubscription(normalizedSymbol, exchange));
    }

    public void unsubscribe(String symbol, ExchangeType exchange) {
        String normalizedSymbol = normalizeSymbol(symbol);
        subscriptions.remove(key(normalizedSymbol, exchange));
    }

    public List<MarketSubscription> activeSubscriptions() {
        return subscriptions.values().stream()
            .sorted(Comparator.comparing(MarketSubscription::symbol).thenComparing(s -> s.exchange().name()))
            .toList();
    }

    public List<MarketSubscriptionResponse> list() {
        List<MarketSubscriptionResponse> rows = new ArrayList<>();
        for (MarketSubscription row : activeSubscriptions()) {
            rows.add(new MarketSubscriptionResponse(row.symbol(), row.exchange()));
        }
        return rows;
    }

    private String normalizeSymbol(String symbol) {
        return symbol == null ? "" : symbol.trim().toUpperCase();
    }

    private String key(String symbol, ExchangeType exchange) {
        return exchange.name() + ":" + symbol;
    }

    public record MarketSubscription(String symbol, ExchangeType exchange) {
    }
}

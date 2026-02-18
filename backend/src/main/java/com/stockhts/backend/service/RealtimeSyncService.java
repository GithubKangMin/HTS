package com.stockhts.backend.service;

import com.stockhts.backend.dto.order.FillSnapshotResponse;
import com.stockhts.backend.dto.order.OrderSnapshotResponse;
import com.stockhts.backend.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RealtimeSyncService {

    private static final Logger log = LoggerFactory.getLogger(RealtimeSyncService.class);

    private final SessionService sessionService;
    private final MarketSubscriptionService marketSubscriptionService;
    private final KisQuoteService kisQuoteService;
    private final KisBrokerService kisBrokerService;
    private final ConditionService conditionService;
    private final WebSocketPublishService wsPublisher;

    private final Map<String, String> orderStateCache = new ConcurrentHashMap<>();
    private final Set<String> fillStateCache = ConcurrentHashMap.newKeySet();

    private volatile boolean orderCachePrimed;
    private volatile boolean fillCachePrimed;

    public RealtimeSyncService(
        SessionService sessionService,
        MarketSubscriptionService marketSubscriptionService,
        KisQuoteService kisQuoteService,
        KisBrokerService kisBrokerService,
        ConditionService conditionService,
        WebSocketPublishService wsPublisher
    ) {
        this.sessionService = sessionService;
        this.marketSubscriptionService = marketSubscriptionService;
        this.kisQuoteService = kisQuoteService;
        this.kisBrokerService = kisBrokerService;
        this.conditionService = conditionService;
        this.wsPublisher = wsPublisher;
    }

    @Scheduled(fixedDelayString = "${kis.realtime.market-poll-ms:1200}")
    public void syncMarket() {
        if (!sessionService.isTokenActive()) {
            return;
        }

        KisSessionContext session = sessionService.requireSessionContext();
        List<MarketSubscriptionService.MarketSubscription> subscriptions = marketSubscriptionService.activeSubscriptions();
        if (subscriptions.isEmpty()) {
            return;
        }

        for (MarketSubscriptionService.MarketSubscription sub : subscriptions) {
            try {
                KisQuoteService.QuoteSnapshot quote = kisQuoteService.fetchQuote(session, sub.symbol(), sub.exchange());
                Map<String, Object> values = new HashMap<>();
                values.put("symbol", quote.symbol());
                values.put("exchange", quote.exchange().name());
                values.put("10", quote.price());
                values.put("13", quote.volume());
                values.put("14", turnover(quote.price(), quote.volume()));
                values.put("change", quote.change());
                values.put("tickTime", quote.tickTime().toString());

                wsPublisher.publishMarket("TICK", "실시간시세", quote.symbol(), values);
            } catch (ApiException ex) {
                if (ex.getCode() == 1700 || ex.getCode() == 1999) {
                    log.debug("Skip market sync for {}:{} - {}", sub.exchange(), sub.symbol(), ex.getMessage());
                } else {
                    log.info("Market sync failed for {}:{} - {}", sub.exchange(), sub.symbol(), ex.getMessage());
                }
            } catch (RuntimeException ex) {
                log.warn("Unexpected market sync error for {}:{}", sub.exchange(), sub.symbol(), ex);
            }
        }
    }

    @Scheduled(fixedDelayString = "${kis.realtime.order-poll-ms:1800}")
    public void syncOrder() {
        if (!sessionService.isTokenActive()) {
            orderStateCache.clear();
            fillStateCache.clear();
            orderCachePrimed = false;
            fillCachePrimed = false;
            return;
        }

        KisSessionContext session = sessionService.requireSessionContext();
        try {
            List<OrderSnapshotResponse> openOrders = kisBrokerService.loadOpenOrders(session);
            syncOrderState(openOrders);
        } catch (ApiException ex) {
            log.debug("Open order sync skipped - {}", ex.getMessage());
        }

        try {
            List<FillSnapshotResponse> fills = kisBrokerService.loadFills(session);
            syncFillState(fills);
        } catch (ApiException ex) {
            log.debug("Fill sync skipped - {}", ex.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${kis.realtime.condition-poll-ms:3500}")
    public void syncCondition() {
        conditionService.pollActiveSubscriptions();
    }

    @Scheduled(fixedDelay = 5000)
    public void heartbeat() {
        wsPublisher.publishSystem("STATUS", "heartbeat", "system", Map.of(
            "time", Instant.now().toString(),
            "status", sessionService.isTokenActive() ? "CONNECTED" : "NO_SESSION"
        ));
    }

    private void syncOrderState(List<OrderSnapshotResponse> rows) {
        if (!orderCachePrimed) {
            orderStateCache.clear();
            for (OrderSnapshotResponse row : rows) {
                orderStateCache.put(row.orderId(), orderFingerprint(row));
            }
            orderCachePrimed = true;
            return;
        }

        Set<String> seen = ConcurrentHashMap.newKeySet();
        for (OrderSnapshotResponse row : rows) {
            seen.add(row.orderId());
            String next = orderFingerprint(row);
            String prev = orderStateCache.put(row.orderId(), next);
            if (prev != null && !prev.equals(next)) {
                wsPublisher.publishOrder("ORDER_EVENT", "주문상태변경", row.symbol(), Map.of(
                    "orderId", row.orderId(),
                    "status", row.status().name(),
                    "filledQty", row.filledQty(),
                    "remainQty", row.remainQty(),
                    "avgPrice", row.avgPrice(),
                    "exchange", row.exchange().name()
                ));
            }
        }

        orderStateCache.keySet().removeIf(orderId -> !seen.contains(orderId));
    }

    private void syncFillState(List<FillSnapshotResponse> rows) {
        if (!fillCachePrimed) {
            fillStateCache.clear();
            for (FillSnapshotResponse row : rows) {
                fillStateCache.add(fillFingerprint(row));
            }
            fillCachePrimed = true;
            return;
        }

        for (FillSnapshotResponse row : rows) {
            String key = fillFingerprint(row);
            if (fillStateCache.add(key)) {
                wsPublisher.publishOrder("FILL_EVENT", "주문체결", row.symbol(), Map.of(
                    "orderId", row.orderId(),
                    "fillQty", row.fillQty(),
                    "fillPrice", row.fillPrice(),
                    "fillTime", row.fillTime().toString()
                ));
            }
        }
    }

    private String orderFingerprint(OrderSnapshotResponse row) {
        return row.status().name()
            + "|" + row.filledQty()
            + "|" + row.remainQty()
            + "|" + row.avgPrice()
            + "|" + row.reason();
    }

    private String fillFingerprint(FillSnapshotResponse row) {
        return row.orderId() + "|" + row.fillTime() + "|" + row.fillQty() + "|" + row.fillPrice();
    }

    private BigDecimal turnover(BigDecimal price, long volume) {
        return price.multiply(BigDecimal.valueOf(Math.max(0L, volume))).setScale(4, RoundingMode.HALF_UP);
    }
}

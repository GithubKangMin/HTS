package com.stockhts.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockhts.backend.dto.condition.ConditionActionResponse;
import com.stockhts.backend.dto.condition.ConditionListResponse;
import com.stockhts.backend.entity.ConditionSubscriptionEntity;
import com.stockhts.backend.exception.ApiException;
import com.stockhts.backend.repository.ConditionSubscriptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ConditionService {

    private static final Logger log = LoggerFactory.getLogger(ConditionService.class);

    private final ConditionSubscriptionRepository subscriptionRepository;
    private final SessionService sessionService;
    private final KisTradingConfig tradingConfig;
    private final KisApiClient kisApiClient;
    private final WebSocketPublishService wsPublisher;
    private final AlertService alertService;
    private final AuditLogService auditLogService;

    private final Map<String, Set<String>> latestSymbolsByCondition = new ConcurrentHashMap<>();

    public ConditionService(
        ConditionSubscriptionRepository subscriptionRepository,
        SessionService sessionService,
        KisTradingConfig tradingConfig,
        KisApiClient kisApiClient,
        WebSocketPublishService wsPublisher,
        AlertService alertService,
        AuditLogService auditLogService
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.sessionService = sessionService;
        this.tradingConfig = tradingConfig;
        this.kisApiClient = kisApiClient;
        this.wsPublisher = wsPublisher;
        this.alertService = alertService;
        this.auditLogService = auditLogService;
    }

    public ConditionListResponse list() {
        if (!sessionService.isTokenActive()) {
            return new ConditionListResponse(0, "세션이 없어 로컬 조건 목록을 표시합니다.", localConditionList());
        }
        if (!tradingConfig.hasHtsId()) {
            return new ConditionListResponse(0, "HTS ID 미설정으로 로컬 조건 목록을 표시합니다.", localConditionList());
        }

        try {
            List<ConditionListResponse.ConditionItem> rows = fetchConditionList(sessionService.requireSessionContext());
            return new ConditionListResponse(0, "OK", rows);
        } catch (ApiException ex) {
            log.info("Condition list fallback - {}", ex.getMessage());
            return new ConditionListResponse(0, "조건검색 목록 조회 실패로 로컬 목록을 표시합니다.", localConditionList());
        }
    }

    public ConditionActionResponse subscribe(String seq) {
        ConditionSubscriptionEntity entry = subscriptionRepository.findByConditionSeq(seq).orElseGet(ConditionSubscriptionEntity::new);
        entry.setConditionSeq(seq);
        entry.setActive(true);
        entry.setUpdatedAt(Instant.now());
        subscriptionRepository.save(entry);

        alertService.push("APP", "INFO", "조건검색 실시간 등록: " + seq);
        auditLogService.log("CONDITION", "SUBSCRIBE", seq);
        return new ConditionActionResponse(0, "Subscribed", seq, true);
    }

    public ConditionActionResponse unsubscribe(String seq) {
        ConditionSubscriptionEntity entry = subscriptionRepository.findByConditionSeq(seq).orElseGet(ConditionSubscriptionEntity::new);
        entry.setConditionSeq(seq);
        entry.setActive(false);
        entry.setUpdatedAt(Instant.now());
        subscriptionRepository.save(entry);

        Set<String> previous = latestSymbolsByCondition.remove(seq);
        if (previous != null) {
            for (String symbol : previous) {
                publishConditionEvent(seq, symbol, "D");
            }
        }

        alertService.push("APP", "INFO", "조건검색 실시간 해제: " + seq);
        auditLogService.log("CONDITION", "UNSUBSCRIBE", seq);
        return new ConditionActionResponse(0, "Unsubscribed", seq, false);
    }

    public void pollActiveSubscriptions() {
        if (!sessionService.isTokenActive() || !tradingConfig.hasHtsId()) {
            return;
        }

        KisSessionContext session = sessionService.requireSessionContext();
        List<ConditionSubscriptionEntity> activeRows = subscriptionRepository.findByActiveTrue();
        Set<String> activeKeys = new HashSet<>();

        for (ConditionSubscriptionEntity row : activeRows) {
            String seq = row.getConditionSeq();
            activeKeys.add(seq);
            try {
                Set<String> currentSymbols = fetchConditionSymbols(session, seq);
                Set<String> previousSymbols = latestSymbolsByCondition.getOrDefault(seq, Collections.emptySet());

                Set<String> entered = new HashSet<>(currentSymbols);
                entered.removeAll(previousSymbols);

                Set<String> exited = new HashSet<>(previousSymbols);
                exited.removeAll(currentSymbols);

                for (String symbol : entered) {
                    publishConditionEvent(seq, symbol, "I");
                }
                for (String symbol : exited) {
                    publishConditionEvent(seq, symbol, "D");
                }

                latestSymbolsByCondition.put(seq, currentSymbols);
            } catch (ApiException ex) {
                log.debug("Condition poll skipped for seq={} - {}", seq, ex.getMessage());
            }
        }

        latestSymbolsByCondition.keySet().removeIf(seq -> !activeKeys.contains(seq));
    }

    private List<ConditionListResponse.ConditionItem> fetchConditionList(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("user_id", tradingConfig.htsId());

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_PSEARCH_TITLE,
            KisApiMapping.domesticPsearchTitleTrId(),
            query,
            true
        );

        List<ConditionListResponse.ConditionItem> rows = new ArrayList<>();
        for (JsonNode node : asArray(json.get("output2"))) {
            String seq = text(node, "seq");
            if (seq.isBlank()) {
                continue;
            }
            String name = text(node, "condition_nm", "name", "query_name");
            rows.add(new ConditionListResponse.ConditionItem(seq, name.isBlank() ? "조건식 " + seq : name));
        }

        if (rows.isEmpty()) {
            return localConditionList();
        }
        return rows;
    }

    private Set<String> fetchConditionSymbols(KisSessionContext session, String seq) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("user_id", tradingConfig.htsId());
        query.put("seq", seq);

        JsonNode json;
        try {
            json = kisApiClient.get(
                session,
                KisApiMapping.DOMESTIC_PSEARCH_RESULT,
                KisApiMapping.domesticPsearchResultTrId(),
                query,
                true
            );
        } catch (ApiException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("종목코드 오류")) {
                return Collections.emptySet();
            }
            throw ex;
        }

        Set<String> symbols = new HashSet<>();
        for (JsonNode node : asArray(json.get("output2"))) {
            String symbol = text(node, "code", "shcode", "pdno", "stck_shrn_iscd", "ovrs_pdno", "symbol");
            if (!symbol.isBlank()) {
                symbols.add(symbol.trim().toUpperCase());
            }
        }
        return symbols;
    }

    private void publishConditionEvent(String seq, String symbol, String action) {
        Map<String, Object> values = new HashMap<>();
        values.put("conditionSeq", seq);
        values.put("action", action);
        values.put("symbol", symbol);
        values.put("tickTime", Instant.now().toString());

        wsPublisher.publishCondition("REAL", "조건검색", symbol, values);
        alertService.push("APP", "INFO", "조건검색 " + action + ": " + seq + " / " + symbol);
        auditLogService.log("CONDITION", "EVENT_" + action, seq + ":" + symbol);
    }

    private List<ConditionListResponse.ConditionItem> localConditionList() {
        List<ConditionListResponse.ConditionItem> rows = new ArrayList<>();
        for (ConditionSubscriptionEntity row : subscriptionRepository.findAll()) {
            String seq = row.getConditionSeq();
            if (seq != null && !seq.isBlank()) {
                rows.add(new ConditionListResponse.ConditionItem(seq, "조건식 " + seq));
            }
        }
        if (rows.isEmpty()) {
            rows.add(new ConditionListResponse.ConditionItem("1", "조건식 1"));
            rows.add(new ConditionListResponse.ConditionItem("2", "조건식 2"));
            rows.add(new ConditionListResponse.ConditionItem("3", "조건식 3"));
        }
        return rows;
    }

    private List<JsonNode> asArray(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (node.isArray()) {
            List<JsonNode> rows = new ArrayList<>();
            node.forEach(rows::add);
            return rows;
        }
        return List.of(node);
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
}

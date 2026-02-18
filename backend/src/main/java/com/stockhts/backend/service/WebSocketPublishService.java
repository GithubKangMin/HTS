package com.stockhts.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockhts.backend.dto.ws.RealtimeMessage;
import com.stockhts.backend.websocket.ConditionWebSocketHandler;
import com.stockhts.backend.websocket.MarketWebSocketHandler;
import com.stockhts.backend.websocket.OrderWebSocketHandler;
import com.stockhts.backend.websocket.SystemWebSocketHandler;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

@Service
public class WebSocketPublishService {

    private final ObjectMapper objectMapper;
    private final MarketWebSocketHandler marketHandler;
    private final OrderWebSocketHandler orderHandler;
    private final ConditionWebSocketHandler conditionHandler;
    private final SystemWebSocketHandler systemHandler;

    public WebSocketPublishService(
        ObjectMapper objectMapper,
        MarketWebSocketHandler marketHandler,
        OrderWebSocketHandler orderHandler,
        ConditionWebSocketHandler conditionHandler,
        SystemWebSocketHandler systemHandler
    ) {
        this.objectMapper = objectMapper;
        this.marketHandler = marketHandler;
        this.orderHandler = orderHandler;
        this.conditionHandler = conditionHandler;
        this.systemHandler = systemHandler;
    }

    public void publishMarket(String type, String name, String item, Map<String, Object> values) {
        marketHandler.broadcast(toJson(new RealtimeMessage(type, name, item, values, Instant.now())));
    }

    public void publishOrder(String type, String name, String item, Map<String, Object> values) {
        orderHandler.broadcast(toJson(new RealtimeMessage(type, name, item, values, Instant.now())));
    }

    public void publishCondition(String type, String name, String item, Map<String, Object> values) {
        conditionHandler.broadcast(toJson(new RealtimeMessage(type, name, item, values, Instant.now())));
    }

    public void publishSystem(String type, String name, String item, Map<String, Object> values) {
        systemHandler.broadcast(toJson(new RealtimeMessage(type, name, item, values, Instant.now())));
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            return "{\"type\":\"ERROR\",\"name\":\"json_serialize_failed\"}";
        }
    }
}

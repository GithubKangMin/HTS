package com.stockhts.backend.config;

import com.stockhts.backend.websocket.ConditionWebSocketHandler;
import com.stockhts.backend.websocket.MarketWebSocketHandler;
import com.stockhts.backend.websocket.OrderWebSocketHandler;
import com.stockhts.backend.websocket.SystemWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final MarketWebSocketHandler marketHandler;
    private final OrderWebSocketHandler orderHandler;
    private final ConditionWebSocketHandler conditionHandler;
    private final SystemWebSocketHandler systemHandler;

    public WebSocketConfig(
        MarketWebSocketHandler marketHandler,
        OrderWebSocketHandler orderHandler,
        ConditionWebSocketHandler conditionHandler,
        SystemWebSocketHandler systemHandler
    ) {
        this.marketHandler = marketHandler;
        this.orderHandler = orderHandler;
        this.conditionHandler = conditionHandler;
        this.systemHandler = systemHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(marketHandler, "/ws/market").setAllowedOriginPatterns("*");
        registry.addHandler(orderHandler, "/ws/order").setAllowedOriginPatterns("*");
        registry.addHandler(conditionHandler, "/ws/condition").setAllowedOriginPatterns("*");
        registry.addHandler(systemHandler, "/ws/system").setAllowedOriginPatterns("*");
    }
}

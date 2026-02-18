package com.stockhts.backend.websocket;

import org.springframework.stereotype.Component;

@Component
public class MarketWebSocketHandler extends AbstractBroadcastWebSocketHandler {

    @Override
    protected String channelName() {
        return "market";
    }
}

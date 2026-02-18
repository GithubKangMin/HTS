package com.stockhts.backend.websocket;

import org.springframework.stereotype.Component;

@Component
public class OrderWebSocketHandler extends AbstractBroadcastWebSocketHandler {

    @Override
    protected String channelName() {
        return "order";
    }
}

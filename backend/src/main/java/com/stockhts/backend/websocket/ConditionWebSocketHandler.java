package com.stockhts.backend.websocket;

import org.springframework.stereotype.Component;

@Component
public class ConditionWebSocketHandler extends AbstractBroadcastWebSocketHandler {

    @Override
    protected String channelName() {
        return "condition";
    }
}

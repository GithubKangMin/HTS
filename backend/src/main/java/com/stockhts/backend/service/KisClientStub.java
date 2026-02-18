package com.stockhts.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class KisClientStub {

    @Value("${kis.live-base-url:https://openapi.koreainvestment.com:9443}")
    private String liveBaseUrl;

    @Value("${kis.mock-base-url:https://openapivts.koreainvestment.com:29443}")
    private String mockBaseUrl;

    public Map<String, String> endpointInfo(boolean mock) {
        return Map.of(
            "baseUrl", mock ? mockBaseUrl : liveBaseUrl,
            "ws", (mock ? "ws://ops.koreainvestment.com:31000" : "ws://ops.koreainvestment.com:21000") + KisApiMapping.WS_URI
        );
    }
}

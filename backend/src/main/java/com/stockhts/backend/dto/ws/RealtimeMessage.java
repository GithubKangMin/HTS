package com.stockhts.backend.dto.ws;

import java.time.Instant;
import java.util.Map;

public record RealtimeMessage(
    String type,
    String name,
    String item,
    Map<String, Object> values,
    Instant eventTime
) {
}

package com.stockhts.backend.dto.alert;

import java.time.Instant;

public record AlertResponse(
    long id,
    String channel,
    String level,
    String message,
    Instant createdAt
) {
}

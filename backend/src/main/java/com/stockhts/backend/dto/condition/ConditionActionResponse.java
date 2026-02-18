package com.stockhts.backend.dto.condition;

public record ConditionActionResponse(
    int returnCode,
    String returnMsg,
    String seq,
    boolean active
) {
}

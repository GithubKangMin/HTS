package com.stockhts.backend.dto.condition;

import java.util.List;

public record ConditionListResponse(
    int returnCode,
    String returnMsg,
    List<ConditionItem> data
) {

    public record ConditionItem(String seq, String name) {
    }
}

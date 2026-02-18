package com.stockhts.backend.dto.symbol;

import java.util.List;

public record SymbolSearchResponse(
    int returnCode,
    String returnMsg,
    List<SymbolSearchItemResponse> data
) {
}


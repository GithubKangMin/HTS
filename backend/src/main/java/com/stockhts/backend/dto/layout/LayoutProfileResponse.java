package com.stockhts.backend.dto.layout;

public record LayoutProfileResponse(
    int returnCode,
    String returnMsg,
    String profileName,
    String layoutJson
) {
}

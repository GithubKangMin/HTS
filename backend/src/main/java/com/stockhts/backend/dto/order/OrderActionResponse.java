package com.stockhts.backend.dto.order;

public record OrderActionResponse(
    int returnCode,
    String returnMsg,
    String orderId,
    String status
) {
}

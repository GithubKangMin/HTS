package com.stockhts.backend.dto;

public record BaseResponse(int returnCode, String returnMsg) {

    public static BaseResponse ok(String message) {
        return new BaseResponse(0, message);
    }

    public static BaseResponse fail(String message) {
        return new BaseResponse(1, message);
    }
}

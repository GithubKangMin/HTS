package com.stockhts.backend.dto.credential;

public record CredentialStatusResponse(
    boolean configured,
    String source
) {
}

package com.stockhts.backend.dto.credential;

import jakarta.validation.constraints.NotBlank;

public record CredentialSaveRequest(
    @NotBlank String appKey,
    @NotBlank String secretKey,
    @NotBlank String environment
) {
}

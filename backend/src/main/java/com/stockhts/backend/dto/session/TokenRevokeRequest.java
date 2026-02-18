package com.stockhts.backend.dto.session;

import jakarta.validation.constraints.NotBlank;

public record TokenRevokeRequest(@NotBlank String token) {
}

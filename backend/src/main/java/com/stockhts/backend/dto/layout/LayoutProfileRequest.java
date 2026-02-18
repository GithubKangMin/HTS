package com.stockhts.backend.dto.layout;

import jakarta.validation.constraints.NotBlank;

public record LayoutProfileRequest(
    @NotBlank String profileName,
    @NotBlank String layoutJson
) {
}

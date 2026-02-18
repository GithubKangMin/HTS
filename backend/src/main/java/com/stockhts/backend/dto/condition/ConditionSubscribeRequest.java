package com.stockhts.backend.dto.condition;

import jakarta.validation.constraints.NotBlank;

public record ConditionSubscribeRequest(@NotBlank String seq) {
}

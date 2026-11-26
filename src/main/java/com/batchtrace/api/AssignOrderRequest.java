package com.batchtrace.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AssignOrderRequest(
        @NotBlank String orderNumber,
        @NotNull Long warehouseId,
        @NotBlank String sku,
        @NotBlank String batchCode,
        @Positive int quantity) {
}

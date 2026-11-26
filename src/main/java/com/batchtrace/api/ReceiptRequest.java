package com.batchtrace.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReceiptRequest(
        @NotNull Long warehouseId,
        @NotBlank String sku,
        @NotBlank String supplierName,
        @NotBlank String batchCode,
        @Positive int quantity) {
}

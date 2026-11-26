package com.batchtrace.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RecallRequest(
        @NotBlank String batchCode,
        @NotBlank @Size(max = 500) String reason) {
}

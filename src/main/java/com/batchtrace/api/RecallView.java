package com.batchtrace.api;

import java.time.Instant;
import java.util.List;

public record RecallView(
        Long id,
        String batchCode,
        String supplierName,
        String sku,
        String reason,
        Instant createdAt,
        Instant activatedAt,
        List<OrderView> followUpOrders,
        List<OrderView> stoppedOrders) {
}

package com.batchtrace.api;

import com.batchtrace.domain.CustomerOrder;
import com.batchtrace.domain.FulfillmentStatus;
import com.batchtrace.domain.RecallClassification;
import java.time.Instant;

public record OrderView(
        Long id,
        String orderNumber,
        String warehouseName,
        String sku,
        String productName,
        String batchCode,
        int quantity,
        FulfillmentStatus fulfillmentStatus,
        RecallClassification recallClassification,
        boolean dispatchEligible,
        Instant createdAt,
        Instant dispatchedAt) {
    public static OrderView from(CustomerOrder order, Instant dispatchedAt) {
        boolean dispatchEligible = order.getFulfillmentStatus() == FulfillmentStatus.PACKED
                && order.getRecallClassification() != RecallClassification.STOP_DISPATCH;
        return new OrderView(
                order.getId(),
                order.getOrderNumber(),
                order.getWarehouse().getName(),
                order.getBatch().getProduct().getSku(),
                order.getBatch().getProduct().getName(),
                order.getBatch().getBatchCode(),
                order.getQuantity(),
                order.getFulfillmentStatus(),
                order.getRecallClassification(),
                dispatchEligible,
                order.getCreatedAt(),
                dispatchedAt);
    }
}

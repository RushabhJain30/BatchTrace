package com.batchtrace.api;

import com.batchtrace.domain.SupplierBatch;

public record BatchView(
        Long id,
        String batchCode,
        String supplierName,
        String sku,
        String productName,
        String warehouseName,
        int receivedQuantity,
        int availableQuantity,
        boolean recalled) {
    public static BatchView from(SupplierBatch batch) {
        return new BatchView(
                batch.getId(),
                batch.getBatchCode(),
                batch.getSupplierName(),
                batch.getProduct().getSku(),
                batch.getProduct().getName(),
                batch.getWarehouse().getName(),
                batch.getReceivedQuantity(),
                batch.getAvailableQuantity(),
                batch.isRecalled());
    }
}

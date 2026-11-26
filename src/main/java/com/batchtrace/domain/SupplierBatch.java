package com.batchtrace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "supplier_batches")
public class SupplierBatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku", nullable = false)
    private Product product;

    @Column(name = "supplier_name", nullable = false)
    private String supplierName;

    @Column(name = "batch_code", nullable = false, unique = true)
    private String batchCode;

    @Column(name = "received_quantity", nullable = false)
    private int receivedQuantity;

    @Column(name = "available_quantity", nullable = false)
    private int availableQuantity;

    @Column(nullable = false)
    private boolean recalled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SupplierBatch() {
    }

    public SupplierBatch(Warehouse warehouse, Product product, String supplierName, String batchCode, int quantity) {
        this.warehouse = warehouse;
        this.product = product;
        this.supplierName = supplierName;
        this.batchCode = batchCode;
        this.receivedQuantity = quantity;
        this.availableQuantity = quantity;
        this.recalled = false;
        this.createdAt = Instant.now();
    }

    public void receive(int quantity) {
        receivedQuantity += quantity;
        availableQuantity += quantity;
    }

    public void allocate(int quantity) {
        availableQuantity -= quantity;
    }

    public void activateRecall() {
        recalled = true;
    }

    public Long getId() {
        return id;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public Product getProduct() {
        return product;
    }

    public String getSupplierName() {
        return supplierName;
    }

    public String getBatchCode() {
        return batchCode;
    }

    public int getReceivedQuantity() {
        return receivedQuantity;
    }

    public int getAvailableQuantity() {
        return availableQuantity;
    }

    public boolean isRecalled() {
        return recalled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

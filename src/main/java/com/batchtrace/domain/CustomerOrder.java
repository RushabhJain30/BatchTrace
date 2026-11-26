package com.batchtrace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "customer_orders")
public class CustomerOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_number", nullable = false, unique = true)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private SupplierBatch batch;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "fulfillment_status", nullable = false)
    private FulfillmentStatus fulfillmentStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "recall_classification", nullable = false)
    private RecallClassification recallClassification;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CustomerOrder() {
    }

    public CustomerOrder(String orderNumber, Warehouse warehouse, SupplierBatch batch, int quantity) {
        this.orderNumber = orderNumber;
        this.warehouse = warehouse;
        this.batch = batch;
        this.quantity = quantity;
        this.fulfillmentStatus = FulfillmentStatus.PACKED;
        this.recallClassification = RecallClassification.CLEAR;
        this.createdAt = Instant.now();
    }

    public void markShipped() {
        fulfillmentStatus = FulfillmentStatus.SHIPPED;
    }

    public void classify(RecallClassification classification) {
        recallClassification = classification;
    }

    public Long getId() {
        return id;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public SupplierBatch getBatch() {
        return batch;
    }

    public int getQuantity() {
        return quantity;
    }

    public FulfillmentStatus getFulfillmentStatus() {
        return fulfillmentStatus;
    }

    public RecallClassification getRecallClassification() {
        return recallClassification;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

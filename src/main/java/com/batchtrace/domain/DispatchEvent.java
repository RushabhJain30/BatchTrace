package com.batchtrace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "dispatch_events")
public class DispatchEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private CustomerOrder order;

    @Column(name = "dispatched_at", nullable = false)
    private Instant dispatchedAt;

    protected DispatchEvent() {
    }

    public DispatchEvent(CustomerOrder order) {
        this.order = order;
        this.dispatchedAt = Instant.now();
    }

    public CustomerOrder getOrder() {
        return order;
    }

    public Instant getDispatchedAt() {
        return dispatchedAt;
    }
}

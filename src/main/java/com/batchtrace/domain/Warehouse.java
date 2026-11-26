package com.batchtrace.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "warehouses")
public class Warehouse {
    @Id
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    protected Warehouse() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}

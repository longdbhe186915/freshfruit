package com.group6.freshfruit.entity.catalog;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Đơn vị cân (kg, g), chỉ đọc. Bảng weight_units. */
@Entity
@Table(name = "weight_units")
public class WeightUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code")
    private String code;

    @Column(name = "name")
    private String name;

    @Column(name = "factor_to_kg", precision = 12, scale = 6)
    private BigDecimal factorToKg;

    @Column(name = "is_active")
    private boolean active;

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public BigDecimal getFactorToKg() { return factorToKg; }
    public boolean isActive() { return active; }
}

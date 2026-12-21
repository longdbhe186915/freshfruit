package com.group6.freshfruit.entity.catalog;

import jakarta.persistence.*;

/** Batchại cây, dùng để tính hạn dùng. Bảng plant_types. */
@Entity
@Table(name = "plant_types")
public class FruitType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name")
    private String name;

    @Column(name = "shelf_life_days")
    private int shelfLifeDays;

    @Column(name = "is_active")
    private boolean active;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getShelfLifeDays() { return shelfLifeDays; }
    public void setShelfLifeDays(int shelfLifeDays) { this.shelfLifeDays = shelfLifeDays; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}

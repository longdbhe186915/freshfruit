package com.group6.freshfruit.entity.catalog;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;

/** Sản phẩm. Mùa nằm ở bảng product_seasons. Bảng products. */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id")
    private Long shopId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "plant_type_id")
    private Long plantTypeId;

    @Column(name = "name")
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "status_code")
    private String statusCode;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }
    public Long getPlantTypeId() { return plantTypeId; }
    public void setPlantTypeId(Long plantTypeId) { this.plantTypeId = plantTypeId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }

    @ElementCollection
    @CollectionTable(name = "product_seasons", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "season_code")
    private Set<String> seasons = new HashSet<>();

    public Set<String> getSeasons() { return seasons; }

    public boolean isOnSale() { return "on_sale".equals(statusCode); }
}

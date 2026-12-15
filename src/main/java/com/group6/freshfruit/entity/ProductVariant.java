package com.group6.freshfruit.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Biến thể (quy cách) của sản phẩm, mỗi biến thể một SKU. Bảng product_variants. */
@Entity
@Table(name = "product_variants")
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "sku", updatable = false)
    private String sku;

    @Column(name = "quantity", precision = 12, scale = 3)
    private BigDecimal quantity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "weight_unit_id")
    private WeightUnit unit;

    @Column(name = "status_code")
    private String statusCode;

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public WeightUnit getUnit() { return unit; }
    public void setUnit(WeightUnit unit) { this.unit = unit; }
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }

    public boolean isOnSale() { return "on_sale".equals(statusCode); }
}

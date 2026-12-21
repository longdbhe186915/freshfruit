package com.group6.freshfruit.entity.catalog;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Lịch sử giá: chỉ thêm dòng mới, không sửa. Bảng variant_prices. */
@Entity
@Table(name = "variant_prices")
public class VariantPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "price", precision = 15, scale = 2)
    private BigDecimal price;

    @Column(name = "effective_from")
    private LocalDateTime effectiveFrom;

    @Column(name = "changed_by")
    private Long changedBy;

    public Long getId() { return id; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getPrice() { return price; }
    public LocalDateTime getEffectiveFrom() { return effectiveFrom; }
    public Long getChangedBy() { return changedBy; }
}

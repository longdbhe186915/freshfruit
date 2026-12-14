package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Kết quả kiểm chất lượng một dòng phiếu mua. */
public record LineCheckRequest(
        @NotNull @DecimalMin("0") BigDecimal kg_dat,
        @NotNull @DecimalMin("0") BigDecimal kg_khong_dat,
        @Size(max = 255) String ly_do) {}

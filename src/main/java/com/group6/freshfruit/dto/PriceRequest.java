package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Đặt giá bán mới. */
public record PriceRequest(
        @NotNull Long sku_id,
        @NotNull @DecimalMin("1") BigDecimal gia) {}

package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Đặt giá bán mới. */
public record PriceRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long sku_id,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "1", message = "Giá trị phải từ {value} trở lên.") BigDecimal gia) {}

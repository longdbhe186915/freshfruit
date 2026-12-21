package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

/** Ngưỡng cảnh báo tồn thấp (kg) của một sản phẩm. Để trống là bỏ ngưỡng, sản phẩm đó không bị cảnh báo. */
public record LowStockRequest(
        @DecimalMin(value = "0.001", message = "Giá trị phải từ {value} trở lên.")
        @DecimalMax(value = "999999999", message = "Giá trị không được vượt quá {value}.") BigDecimal nguong_kg) {}

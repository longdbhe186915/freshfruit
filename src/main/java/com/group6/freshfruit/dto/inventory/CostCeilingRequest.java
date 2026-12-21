package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

/** Giá vốn tối đa (đồng mỗi kg, màn hình đổi sang kg hoặc g theo biến thể) của một biến thể. Để trống là bỏ giá trần, biến thể đó không bị cảnh báo khi duyệt đơn. */
public record CostCeilingRequest(
        @DecimalMin(value = "1", message = "Giá vốn tối đa phải từ {value} đồng mỗi kg trở lên.")
        @DecimalMax(value = "999999999", message = "Giá vốn tối đa không được vượt quá {value}.") BigDecimal gia_von_toi_da) {}

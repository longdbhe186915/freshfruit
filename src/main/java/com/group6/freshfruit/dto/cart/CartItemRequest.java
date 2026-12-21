package com.group6.freshfruit.dto.cart;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Thêm một SKU vào giỏ (cộng dồn nếu đã có) hoặc đổi số lượng một dòng. */
public record CartItemRequest(Long sku_id, @NotNull(message = "Bắt buộc chọn hoặc nhập.") @Min(value = 1, message = "Giá trị phải từ {value} trở lên.")
        @Max(value = 99, message = "Mỗi sản phẩm tối đa {value}.") Integer so_luong) {}

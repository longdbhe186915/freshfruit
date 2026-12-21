package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Thêm / sửa biến thể. san_pham_id chỉ cần khi thêm. gia (tuỳ chọn): đặt giá bán cùng lúc, ghi vào lịch sử giá. */
public record ProductVariantRequest(
        Long san_pham_id,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0.001", message = "Giá trị phải từ {value} trở lên.") BigDecimal so_luong,
        @NotBlank(message = "Không được để trống.") String don_vi,
        @jakarta.validation.constraints.DecimalMin("1") BigDecimal gia) {}

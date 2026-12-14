package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Thêm / sửa biến thể. san_pham_id chỉ cần khi thêm. */
public record BienTheRequest(
        Long san_pham_id,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0.001", message = "Giá trị phải từ {value} trở lên.") BigDecimal so_luong,
        @NotBlank(message = "Không được để trống.") String don_vi) {}

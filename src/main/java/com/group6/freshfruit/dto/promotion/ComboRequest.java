package com.group6.freshfruit.dto.promotion;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Tạo hoặc sửa combo. `thanh_phan` là map `variant_id → số lượng`, mỗi số lượng nguyên dương.
 * `trang_thai` chỉ nhận draft/active/inactive; form tạo có thể bỏ trống (mặc định draft).
 */
public record ComboRequest(
        @NotBlank(message = "Không được để trống.") @Size(max = 200, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Size(max = 1000, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String mo_ta,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0", message = "Giá combo không được âm.") BigDecimal gia,
        @NotEmpty(message = "Combo phải có ít nhất một thành phần.")
        Map<@NotNull(message = "Bắt buộc chọn hoặc nhập.") Long, @NotNull(message = "Bắt buộc chọn hoặc nhập.") @Min(value = 1, message = "Giá trị phải từ {value} trở lên.") Integer> thanh_phan,
        String trang_thai) {}

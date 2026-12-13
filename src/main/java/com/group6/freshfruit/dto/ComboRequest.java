package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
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
        @NotBlank @Size(max = 200) String ten,
        @Size(max = 1000) String mo_ta,
        @NotNull @DecimalMin(value = "0", message = "Giá combo không được âm.") BigDecimal gia,
        @NotEmpty(message = "Combo phải có ít nhất một thành phần.")
        Map<@NotNull Long, @NotNull @jakarta.validation.constraints.Min(1) Integer> thanh_phan,
        String trang_thai) {}

package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Kết quả kiểm chất lượng một dòng phiếu mua. */
public record KiemTraRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0", message = "Giá trị phải từ {value} trở lên.") BigDecimal kg_dat,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0", message = "Giá trị phải từ {value} trở lên.") BigDecimal kg_khong_dat,
        @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ly_do) {}

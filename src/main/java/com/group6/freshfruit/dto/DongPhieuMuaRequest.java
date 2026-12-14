package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Một dòng của phiếu mua: sản phẩm, khối lượng, giá, ngày thu hoạch, hạn dùng. */
public record DongPhieuMuaRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long san_pham_id,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0.001", message = "Giá trị phải từ {value} trở lên.") BigDecimal khoi_luong_kg,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "1", message = "Giá trị phải từ {value} trở lên.") BigDecimal don_gia,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") LocalDate ngay_thu_hoach,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") LocalDate han_dung,
        @Size(max = 50, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ma_lo_ncc) {}

package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Kết quả kiểm chất lượng một dòng phiếu mua. han_dung là hạn dùng thật đọc trên hàng; bỏ trống thì lấy hạn cam kết của phiếu. */
public record LineCheckRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0", message = "Giá trị phải từ {value} trở lên.") BigDecimal kg_dat,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0", message = "Giá trị phải từ {value} trở lên.") BigDecimal kg_khong_dat,
        @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ly_do,
        LocalDate han_dung) {

    public LineCheckRequest(BigDecimal kg_dat, BigDecimal kg_khong_dat, String ly_do) {
        this(kg_dat, kg_khong_dat, ly_do, null);
    }
}

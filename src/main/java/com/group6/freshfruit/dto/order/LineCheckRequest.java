package com.group6.freshfruit.dto.order;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Kết quả kiểm chất lượng một dòng phiếu mua: đạt thì nhận cả dòng, không đạt thì từ chối cả dòng (cần ly_do). han_dung là hạn dùng thật đọc trên hàng; bỏ trống thì lấy hạn cam kết của phiếu. */
public record LineCheckRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Boolean dat,
        @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ly_do,
        LocalDate han_dung) {
}

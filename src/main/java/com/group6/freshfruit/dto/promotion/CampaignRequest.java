package com.group6.freshfruit.dto.promotion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Tạo/sửa chiến dịch khuyến mãi.
 * `san_pham` là danh sách id sản phẩm theo thứ tự hiển thị; gửi danh sách đầy đủ mỗi lần lưu.
 * Ngày dạng `yyyy-MM-dd` hoặc `yyyy-MM-ddTHH:mm`.
 */
public record CampaignRequest(
        @NotBlank(message = "Không được để trống.") @Size(max = 200, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Size(max = 500, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String banner,
        @Size(max = 1000, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String mo_ta,
        @NotBlank(message = "Không được để trống.") String bat_dau,
        @NotBlank(message = "Không được để trống.") String ket_thuc,
        @NotEmpty(message = "Chọn ít nhất một sản phẩm cho chiến dịch.")
        List<Long> san_pham,
        @Pattern(regexp = "draft|active|ended", message = "Trạng thái chiến dịch không hợp lệ.")
        String trang_thai) {}

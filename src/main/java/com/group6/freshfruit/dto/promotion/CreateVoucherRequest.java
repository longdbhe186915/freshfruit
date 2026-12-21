package com.group6.freshfruit.dto.promotion;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Tạo voucher phía shop.
 * - `loai` = percent (giảm theo %) hoặc fixed (giảm số tiền).
 * - `nguoi_nhan_id` khác NULL là voucher riêng: service ép `so_luong = 1` theo CHECK của DB.
 * - Ngày dạng `yyyy-MM-dd` hoặc `yyyy-MM-ddTHH:mm` để ô `datetime-local` gửi lên được.
 */
public record CreateVoucherRequest(
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "[A-Z0-9_-]{3,50}", message = "Mã chỉ gồm chữ in hoa, số, gạch.")
        String ma,
        @NotBlank(message = "Không được để trống.") @Size(max = 200, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "percent|fixed", message = "Loại giảm phải là percent hoặc fixed.")
        String loai,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0.01", message = "Giá trị giảm phải lớn hơn 0.")
        BigDecimal gia_tri,
        @DecimalMin(value = "0.01", message = "Trần giảm phải lớn hơn 0.")
        BigDecimal tran_giam,
        @DecimalMin(value = "0", message = "Đơn tối thiểu không được âm.")
        BigDecimal don_toi_thieu,
        @Min(value = 1, message = "Số lượng phải từ 1 trở lên.")
        @Max(value = 1_000_000, message = "Số lượng quá lớn.")
        Integer so_luong,
        @Min(value = 1, message = "Lượt dùng tối đa mỗi khách phải từ 1 trở lên.")
        @Max(value = 1_000_000, message = "Lượt dùng tối đa mỗi khách quá lớn.")
        Integer so_lan_toi_da_moi_khach,
        @NotBlank(message = "Không được để trống.") String bat_dau,
        @NotBlank(message = "Không được để trống.") String ket_thuc,
        Long nguoi_nhan_id,
        @Size(max = 4, message = "Chọn tối đa bốn hạng.")
        List<@NotBlank(message = "Mã hạng không được để trống.")
             @Pattern(regexp = "member|silver|gold|diamond", message = "Mã hạng không hợp lệ.") String> hang_duoc_dung) {}

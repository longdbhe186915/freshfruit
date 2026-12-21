package com.group6.freshfruit.dto.complaint;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Cấp voucher bồi thường riêng cho một khách (khiếu nại được duyệt).
 * Hệ thống luôn đặt `recipient_user_id = nguoi_nhan_id`, `total_quantity = 1` và lưu luôn vào
 * `customer_vouchers` trong cùng giao dịch, nên khách thấy ngay trong kho voucher.
 */
public record GrantCompensationVoucherRequest(
        @NotNull(message = "Chọn khách nhận voucher.") Long nguoi_nhan_id,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "[A-Z0-9_-]{3,50}", message = "Mã chỉ gồm chữ in hoa, số, gạch.")
        String ma,
        @NotBlank(message = "Không được để trống.") @Size(max = 200, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "percent|fixed", message = "Loại giảm phải là percent hoặc fixed.")
        String loai,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0.01", message = "Giá trị giảm phải lớn hơn 0.")
        BigDecimal gia_tri,
        @DecimalMin(value = "0.01", message = "Trần giảm phải lớn hơn 0.") BigDecimal tran_giam,
        @DecimalMin(value = "0", message = "Đơn tối thiểu không được âm.") BigDecimal don_toi_thieu,
        @NotBlank(message = "Không được để trống.") String ket_thuc,
        @Size(max = 300, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ly_do) {}

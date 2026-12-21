package com.group6.freshfruit.dto.promotion;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Sửa voucher: trường NULL giữ nguyên. Chỉ sửa được voucher `scheduled`, `active`, `paused`
 * (service kiểm trạng thái + cửa sổ thời gian trước khi ghi).
 */
public record UpdateVoucherRequest(
        @Size(max = 200, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Min(value = 1, message = "Số lượng phải từ 1 trở lên.") Integer so_luong,
        @DecimalMin(value = "0", message = "Đơn tối thiểu không được âm.") BigDecimal don_toi_thieu,
        @DecimalMin(value = "0.01", message = "Trần giảm phải lớn hơn 0.") BigDecimal tran_giam,
        @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}(T\\d{2}:\\d{2})?", message = "Ngày kết thúc không đúng định dạng.")
        String ket_thuc,
        @Size(max = 4, message = "Chọn tối đa bốn hạng.")
        List<@NotBlank(message = "Mã hạng không được để trống.")
             @Pattern(regexp = "member|silver|gold|diamond", message = "Mã hạng không hợp lệ.") String> hang_duoc_dung,
        @Min(value = 1, message = "Lượt dùng tối đa mỗi khách phải từ 1 trở lên.")
        @Max(value = 1_000_000, message = "Lượt dùng tối đa mỗi khách quá lớn.")
        Integer so_lan_toi_da_moi_khach) {}

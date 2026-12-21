package com.group6.freshfruit.dto.reward;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Quy tắc tích và đổi điểm, lưu trong `app_settings`.
 * - `diem_moi_vnd`: số tiền hàng (đồng) để được 1 điểm, ví dụ 10000 = 10.000đ → 1 điểm.
 * - `vnd_moi_diem`: 1 điểm trừ được bao nhiêu đồng khi thanh toán.
 * - `tran_phan_tram`: trần % giá trị hàng được trừ bằng điểm trong một đơn.
 */
public record PointRuleRequest(
        @NotNull @DecimalMin(value = "1", message = "Tỷ lệ tích điểm phải từ 1 đồng.")
        @DecimalMax(value = "100000000", message = "Tỷ lệ tích điểm quá lớn.")
        BigDecimal diem_moi_vnd,
        @NotNull @DecimalMin(value = "1", message = "Giá trị quy đổi phải từ 1 đồng.")
        @DecimalMax(value = "100000000", message = "Giá trị quy đổi quá lớn.")
        BigDecimal vnd_moi_diem,
        @NotNull @DecimalMin(value = "0", message = "Trần không được âm.")
        @DecimalMax(value = "100", message = "Trần không vượt quá 100%.")
        Integer tran_phan_tram,
        @NotNull @Size(min = 4, max = 4) List<@Valid HangRequest> hang_thanh_vien) {

    public record HangRequest(
            @NotBlank @Pattern(regexp = "member|silver|gold|diamond")
            String ma,
            @NotNull @PositiveOrZero @Max(9007199254740991L)
            Long diem_toi_thieu,
            @NotNull @DecimalMin("0.01") @DecimalMax("10.00") @Digits(integer = 2, fraction = 2)
            BigDecimal he_so) {}
}

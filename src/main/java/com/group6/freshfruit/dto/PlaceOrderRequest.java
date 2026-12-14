package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;

/**
 * Đặt hàng từ giỏ. Khóa chống trùng do trình duyệt sinh, gửi lại cùng khóa thì trả lại đơn cũ.
 * `voucher_id` và `diem_su_dung` để trống được: đơn cũ hoặc khách không dùng khuyến mãi vẫn đặt như trước.
 */
public record PlaceOrderRequest(
        @NotNull Long dia_chi_id,
        Long khung_gio_id,
        @NotNull LocalDate ngay_giao,
        @NotBlank @Pattern(regexp = "cod|online") String phuong_thuc,
        @NotBlank String khoa_chong_trung,
        Long voucher_id,
        @PositiveOrZero(message = "Số điểm không được âm.") Integer diem_su_dung) {

    /** Đặt đơn không khuyến mãi, giữ chữ ký cũ để test và luồng cũ không phải đổi. */
    public PlaceOrderRequest(Long dia_chi_id, Long khung_gio_id, LocalDate ngay_giao, String phuong_thuc, String khoa_chong_trung) {
        this(dia_chi_id, khung_gio_id, ngay_giao, phuong_thuc, khoa_chong_trung, null, 0);
    }

    /** Số điểm khách muốn dùng; thiếu thì coi như 0. */
    public int diem() {
        return diem_su_dung == null ? 0 : diem_su_dung;
    }
}

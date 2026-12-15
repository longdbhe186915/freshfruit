package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Đặt hàng từ giỏ. Khóa chống trùng do trình duyệt sinh, gửi lại cùng khóa thì trả lại đơn cũ.
 * `voucher_id` và `diem_su_dung` để trống được: đơn cũ hoặc khách không dùng khuyến mãi vẫn đặt như trước.
 * Khách không chọn ngày hay khung giờ giao; client cũ còn gửi `ngay_giao`, `khung_gio_id` thì Jackson bỏ qua.
 */
public record PlaceOrderRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long dia_chi_id,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "cod|online", message = "Định dạng không hợp lệ.") String phuong_thuc,
        @NotBlank(message = "Không được để trống.") String khoa_chong_trung,
        Long voucher_id,
        @PositiveOrZero(message = "Số điểm không được âm.") Integer diem_su_dung) {

<<<<<<< HEAD:src/main/java/com/group6/freshfruit/dto/DatHangRequest.java
    /** Đặt đơn không khuyến mãi, gọn cho test và luồng không dùng voucher, điểm. */
    public DatHangRequest(Long dia_chi_id, String phuong_thuc, String khoa_chong_trung) {
        this(dia_chi_id, phuong_thuc, khoa_chong_trung, null, 0);
=======
    /** Đặt đơn không khuyến mãi, giữ chữ ký cũ để test và luồng cũ không phải đổi. */
    public PlaceOrderRequest(Long dia_chi_id, LocalDate ngay_giao, String phuong_thuc, String khoa_chong_trung) {
        this(dia_chi_id, ngay_giao, phuong_thuc, khoa_chong_trung, null, 0);
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/dto/PlaceOrderRequest.java
    }

    /** Số điểm khách muốn dùng; thiếu thì coi như 0. */
    public int diem() {
        return diem_su_dung == null ? 0 : diem_su_dung;
    }
}

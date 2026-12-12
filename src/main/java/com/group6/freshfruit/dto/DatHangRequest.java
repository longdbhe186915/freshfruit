package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

/** Đặt hàng từ giỏ. Khóa chống trùng do trình duyệt sinh, gửi lại cùng khóa thì trả lại đơn cũ. */
public record DatHangRequest(
        @NotNull Long dia_chi_id,
        Long khung_gio_id,
        @NotNull LocalDate ngay_giao,
        @NotBlank @Pattern(regexp = "cod|online") String phuong_thuc,
        @NotBlank String khoa_chong_trung) {}

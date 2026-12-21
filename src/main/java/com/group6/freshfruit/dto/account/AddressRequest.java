package com.group6.freshfruit.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thêm hoặc sửa địa chỉ giao hàng. */
public record AddressRequest(
        @NotBlank(message = "Nhập họ tên người nhận.")
        @Size(max = 150, message = "Họ tên tối đa 150 ký tự.")
        String ten_nguoi_nhan,
        @NotBlank(message = "Nhập số điện thoại.")
        @Pattern(regexp = "0\\d{9}", message = "Số điện thoại gồm 10 số, bắt đầu bằng 0.")
        String sdt,
        @NotBlank(message = "Nhập địa chỉ nhận hàng.")
        @Size(max = 500, message = "Địa chỉ tối đa 500 ký tự.")
        String dia_chi,
        Long vung_id,
        @Size(max = 5) String tinh_ma,
        @Size(max = 5) String xa_ma) {
    public AddressRequest(String ten, String sdt, String diaChi, Long vungId) {
        this(ten, sdt, diaChi, vungId, null, null);
    }
}

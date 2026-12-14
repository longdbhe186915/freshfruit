package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thêm hoặc sửa địa chỉ giao hàng. */
public record AddressRequest(
        @NotBlank @Size(max = 150) String ten_nguoi_nhan,
        @NotBlank @Pattern(regexp = "0\\d{9}", message = "Số điện thoại gồm 10 số, bắt đầu bằng 0.") String sdt,
        @NotBlank @Size(max = 500) String dia_chi,
        @NotNull Long vung_id) {}

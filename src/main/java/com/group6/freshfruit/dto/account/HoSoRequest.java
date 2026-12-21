package com.group6.freshfruit.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sửa họ tên và SĐT. Email không nhận từ client. */
public record HoSoRequest(
        @NotBlank(message = "Nhập họ và tên.") @Size(max = 150, message = "Tối đa 150 ký tự.") String ho_ten,
        @NotBlank(message = "Nhập số điện thoại.")
        @Pattern(regexp = "0\\d{9}", message = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0.") String sdt) {}

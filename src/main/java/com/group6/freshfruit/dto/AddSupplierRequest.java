package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thêm nhà cung cấp. */
public record AddSupplierRequest(
        @NotBlank @Size(max = 150) String ten,
        @NotBlank @Pattern(regexp = "0\\d{9,10}", message = "Số điện thoại phải bắt đầu bằng 0 và có 10 hoặc 11 chữ số.") String sdt,
        @NotBlank @Size(max = 255) String dia_chi,
        @Size(max = 500) String hop_dong_url,
        @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "Ngày ký phải dạng năm-tháng-ngày.") String ngay_ky,
        @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "Ngày hết hạn phải dạng năm-tháng-ngày.") String het_han) {

    /** Thêm chưa kèm hợp đồng. */
    public AddSupplierRequest(String ten, String sdt, String dia_chi) {
        this(ten, sdt, dia_chi, null, null, null);
    }
}

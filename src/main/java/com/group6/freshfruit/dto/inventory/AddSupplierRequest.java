package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thêm nhà cung cấp. */
public record AddSupplierRequest(
        @NotBlank(message = "Không được để trống.") @Size(max = 150, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "0\\d{9,10}", message = "Số điện thoại phải bắt đầu bằng 0 và có 10 hoặc 11 chữ số.") String sdt,
        @NotBlank(message = "Không được để trống.") @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String dia_chi,
        @Size(max = 500, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String hop_dong_url,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "Ngày ký phải dạng năm-tháng-ngày.") String ngay_ky,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "Ngày hết hạn phải dạng năm-tháng-ngày.") String het_han) {

    /** Dựng trong test, không qua @Valid nên không bị bắt buộc ngày. */
    public AddSupplierRequest(String ten, String sdt, String dia_chi) {
        this(ten, sdt, dia_chi, null, null, null);
    }
}

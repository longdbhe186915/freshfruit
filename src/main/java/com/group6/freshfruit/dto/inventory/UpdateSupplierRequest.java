package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sửa nhà cung cấp: trường nào bỏ trống (null) thì giữ nguyên; hợp đồng gửi chuỗi rỗng thì xóa. Ngày dạng yyyy-MM-dd. */
public record UpdateSupplierRequest(
        @Size(max = 150, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Pattern(regexp = "0\\d{9,10}", message = "Số điện thoại phải bắt đầu bằng 0 và có 10 hoặc 11 chữ số.") String sdt,
        @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String dia_chi,
        Boolean hoat_dong,
        @Size(max = 500, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String hop_dong_url,
        @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "Ngày ký phải dạng năm-tháng-ngày.") String ngay_ky,
        @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "Ngày hết hạn phải dạng năm-tháng-ngày.") String het_han) {}

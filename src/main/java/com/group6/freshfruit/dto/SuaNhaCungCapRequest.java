package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sửa nhà cung cấp: trường nào bỏ trống thì giữ nguyên. */
public record SuaNhaCungCapRequest(
        @Size(max = 150, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Pattern(regexp = "\\d{9,15}", message = "Định dạng không hợp lệ.") String sdt,
        @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String dia_chi,
        Boolean hoat_dong) {}

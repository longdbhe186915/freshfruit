package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thêm nhà cung cấp. */
public record ThemNhaCungCapRequest(
        @NotBlank(message = "Không được để trống.") @Size(max = 150, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "\\d{9,15}", message = "Định dạng không hợp lệ.") String sdt,
        @NotBlank(message = "Không được để trống.") @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String dia_chi) {}

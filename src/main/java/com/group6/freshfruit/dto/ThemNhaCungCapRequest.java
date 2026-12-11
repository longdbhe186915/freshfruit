package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Thêm nhà cung cấp. */
public record ThemNhaCungCapRequest(
        @NotBlank @Size(max = 150) String ten,
        @NotBlank @Pattern(regexp = "\\d{9,15}") String sdt,
        @NotBlank @Size(max = 255) String dia_chi) {}

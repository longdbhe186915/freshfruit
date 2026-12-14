package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sửa nhà cung cấp: trường nào bỏ trống thì giữ nguyên. */
public record UpdateSupplierRequest(
        @Size(max = 150) String ten,
        @Pattern(regexp = "\\d{9,15}") String sdt,
        @Size(max = 255) String dia_chi,
        Boolean hoat_dong) {}

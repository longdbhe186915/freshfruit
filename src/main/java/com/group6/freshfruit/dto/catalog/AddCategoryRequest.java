package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Thêm danh mục. */
public record AddCategoryRequest(
        @NotBlank(message = "Không được để trống.") @Size(max = 100, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Size(max = 500, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String mo_ta) {}

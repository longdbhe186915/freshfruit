package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.Size;

/** Sửa danh mục: trường nào bỏ trống thì giữ nguyên. */
public record UpdateCategoryRequest(
        @Size(max = 100, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        @Size(max = 500, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String mo_ta,
        Integer thu_tu,
        Boolean hien_thi) {}

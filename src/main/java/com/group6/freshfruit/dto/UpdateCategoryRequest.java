package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Size;

/** Sửa danh mục: trường nào bỏ trống thì giữ nguyên. */
public record UpdateCategoryRequest(
        @Size(max = 100) String ten,
        @Size(max = 500) String mo_ta,
        Integer thu_tu,
        Boolean hien_thi) {}

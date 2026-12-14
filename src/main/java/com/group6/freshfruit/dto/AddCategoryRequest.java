package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Thêm danh mục. */
public record AddCategoryRequest(
        @NotBlank @Size(max = 100) String ten,
        @Size(max = 500) String mo_ta) {}

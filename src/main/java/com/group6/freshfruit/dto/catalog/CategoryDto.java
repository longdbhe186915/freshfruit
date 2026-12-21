package com.group6.freshfruit.dto.catalog;

/** Một dòng ở màn danh mục. */
public record CategoryDto(
        Long id,
        String ten,
        String mo_ta,
        int thu_tu,
        boolean hien_thi,
        long so_san_pham) {}

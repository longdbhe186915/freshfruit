package com.group6.freshfruit.dto;

/** Một dòng ở màn danh mục. */
public record DanhMucDto(
        Long id,
        String ten,
        String mo_ta,
        int thu_tu,
        boolean hien_thi,
        long so_san_pham) {}

package com.group6.freshfruit.dto;

/** Nhà cung cấp trả về. */
public record NhaCungCapDto(
        Long id,
        String ten,
        String sdt,
        String dia_chi,
        boolean hoat_dong) {}

package com.group6.freshfruit.dto;

import java.math.BigDecimal;

/** Một lần đổi giá. */
public record LichSuGiaDto(
        String thoi_diem,
        String sku,
        String nguoi_doi,
        BigDecimal gia_cu,
        BigDecimal gia_moi) {}

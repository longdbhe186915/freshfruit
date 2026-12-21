package com.group6.freshfruit.dto.catalog;

import java.math.BigDecimal;

/** Một lần đổi giá. */
public record PriceHistoryDto(
        String thoi_diem,
        String sku,
        String nguoi_doi,
        BigDecimal gia_cu,
        BigDecimal gia_moi) {}

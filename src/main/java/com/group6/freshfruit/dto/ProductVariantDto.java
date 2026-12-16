package com.group6.freshfruit.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Một dòng ở màn biến thể. */
public record ProductVariantDto(
        Long id,
        String sku,
        BigDecimal so_luong,
        String don_vi,
        BigDecimal gia,
        boolean dang_ban,
        BigDecimal ton,
        boolean co_phat_sinh,
        Long san_pham_id,
        String ten_san_pham,
        BigDecimal gia_von_toi_da,
        Promotion khuyen_mai,
        LocalDate han_gan_nhat,
        boolean sap_het_han) {}

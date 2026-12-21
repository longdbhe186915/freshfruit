package com.group6.freshfruit.dto.catalog;

import java.util.List;
import java.util.Set;

/** Sản phẩm trả về cho màn quản lý. */
public record ProductDto(
        Long id,
        String ten,
        String mo_ta,
        Long danh_muc_id,
        String ten_danh_muc,
        Long loai_cay_id,
        boolean dang_ban,
        String anh_dai_dien,
        long so_bien_the_dang_ban,
        Set<String> mua,
        List<ImageDto> anh) {}

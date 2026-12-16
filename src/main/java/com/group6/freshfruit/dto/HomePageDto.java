package com.group6.freshfruit.dto;

import java.util.List;

/** Dữ liệu khởi tạo trang chủ công khai: danh mục và nhóm sản phẩm nổi bật. */
public record HomePageDto(
        List<CategorySummary> danh_muc,
        List<ShopProductDto> san_pham,
        List<ShopProductDto> khuyen_mai) {

    public record CategorySummary(Long id, String ten, String anh, int so_san_pham) {}
}

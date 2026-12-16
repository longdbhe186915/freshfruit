package com.group6.freshfruit.dto;

import java.util.List;

/** Dữ liệu khởi tạo trang chủ công khai: giờ mở cửa, danh mục và nhóm sản phẩm nổi bật. */
public record HomePageDto(
        StoreInfo cua_hang,
        List<CategorySummary> danh_muc,
        List<ShopProductDto> san_pham) {

    public record StoreInfo(String gio_mo, String gio_dong, boolean dang_mo) {}

    public record CategorySummary(Long id, String ten, String anh, int so_san_pham) {}
}

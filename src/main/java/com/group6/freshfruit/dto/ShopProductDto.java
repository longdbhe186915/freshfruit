package com.group6.freshfruit.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Sản phẩm trên cửa hàng công khai: giá và quy cách của biến thể rẻ nhất đang bán (sku_id là biến thể đó, dùng để thêm vào giỏ). */
public record ShopProductDto(Long id, String ten, String mo_ta, Long danh_muc_id, String ten_danh_muc,
                                String anh, BigDecimal gia, String quy_cach, Long sku_id, List<String> mua,
                                boolean het_hang, List<Variant> bien_the) {
    public record Variant(Long sku_id, String quy_cach, BigDecimal gia, long so_luong_con_ban,
                          LocalDate han_gan_nhat) {}

    public ShopProductDto(Long id, String ten, String moTa, Long categoryId, String category, String image,
                          BigDecimal price, String unit, Long sku, List<String> seasons) {
        this(id, ten, moTa, categoryId, category, image, price, unit, sku, seasons, false, List.of());
    }
}

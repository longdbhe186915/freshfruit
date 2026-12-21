package com.group6.freshfruit.dto.shop;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import com.group6.freshfruit.dto.promotion.Promotion;

/**
 * Sản phẩm trên cửa hàng công khai: giá và quy cách mặc định là biến thể rẻ nhất đang bán (`sku_id`),
 * kèm danh sách đầy đủ biến thể đang bán và tồn khả dụng do backend tính.
 */
public record ShopProductDto(
        Long id,
        String ten,
        String mo_ta,
        Long danh_muc_id,
        String ten_danh_muc,
        String anh,
        BigDecimal gia,
        String quy_cach,
        Long sku_id,
        List<String> mua,
        Long ton_kha_dung,
        List<VariantDto> bien_the) {

    public ShopProductDto(Long id, String ten, String mo_ta, Long danh_muc_id, String ten_danh_muc,
                          String anh, BigDecimal gia, String quy_cach, Long sku_id, List<String> mua) {
        this(id, ten, mo_ta, danh_muc_id, ten_danh_muc, anh, gia, quy_cach, sku_id, mua, null, List.of());
    }

    /** Một biến thể đang mở bán kèm tồn khả dụng theo đơn vị quy cách của chính biến thể đó. */
    public record VariantDto(Long sku_id, String quy_cach, BigDecimal gia, Long ton_kha_dung, LocalDate han_gan_nhat,
                             BigDecimal gia_goc, Instant ket_thuc_khuyen_mai,
                             @com.fasterxml.jackson.annotation.JsonIgnore Promotion upcoming) {
        public VariantDto(Long sku, String unit, BigDecimal price, Long available, LocalDate expiry) {
            this(sku, unit, price, available, expiry, null, null, null);
        }
        public VariantDto(Long sku, String unit, BigDecimal price, Long available) { this(sku, unit, price, available, null); }
        @com.fasterxml.jackson.annotation.JsonProperty("so_luong_con_ban")
        public long so_luong_con_ban() { return ton_kha_dung == null ? 0 : ton_kha_dung; }
    }
    @com.fasterxml.jackson.annotation.JsonProperty("het_hang")
    public boolean het_hang() { return bien_the != null && !bien_the.isEmpty() && bien_the.stream().allMatch(v -> v.ton_kha_dung() != null && v.ton_kha_dung() <= 0); }
}

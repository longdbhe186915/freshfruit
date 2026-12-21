package com.group6.freshfruit.dto.common;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import com.group6.freshfruit.dto.shop.ShopProductDto;

/** Dữ liệu khởi tạo trang chủ công khai: danh mục và nhóm sản phẩm nổi bật. */
public record HomePageDto(
        List<CategorySummary> danh_muc,
        List<ShopProductDto> san_pham,
        List<ShopProductDto> khuyen_mai,
        List<Upcoming> khuyen_mai_sap_dien_ra) {

    public record Upcoming(Long san_pham_id, Long sku_id, String ten, String anh, String quy_cach,
                           BigDecimal gia, BigDecimal gia_du_kien, Instant bat_dau, Instant ket_thuc) {
        public static Upcoming of(ShopProductDto p, ShopProductDto.VariantDto v) {
            var sale = v.upcoming();
            return new Upcoming(p.id(), v.sku_id(), p.ten(), p.anh(), v.quy_cach(),
                    v.gia(), sale.price(v.gia()), sale.start(), sale.end());
        }
    }

    public record CategorySummary(Long id, String ten, String anh, int so_san_pham) {}
}

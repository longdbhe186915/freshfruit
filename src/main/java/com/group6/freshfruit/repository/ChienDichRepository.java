package com.group6.freshfruit.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Chiến dịch khuyến mãi (`campaigns`) và sản phẩm thuộc chiến dịch (`campaign_products`).
 *
 * LUỒNG: ChienDichService -> ChienDichRepository -> campaigns, campaign_products, products.
 * LƯU Ý KHI SỬA:
 * - `campaign_products` là danh sách thay thế toàn bộ: xóa rồi chèn lại trong cùng transaction.
 * - Trạng thái `draft` không hiện cho khách; `active` chỉ có tác dụng trong cửa sổ starts_at..ends_at.
 * - Sửa chiến dịch đã `ended` trả 409 để hóa đơn/banner cũ không bị đổi nghĩa.
 */
@Repository
public class ChienDichRepository {

    /** Một dòng màn danh sách chiến dịch. */
    public record ChienDich(long id, String ten, String banner, String moTa, LocalDateTime batDau,
            LocalDateTime ketThuc, String trangThai, int soSanPham) {}

    /** Sản phẩm thuộc chiến dịch, kèm danh mục để hiện trong ô chọn. */
    public record SanPhamChienDich(long id, String ten, String tenDanhMuc, int thuTu) {}

    public record ChiTiet(ChienDich chienDich, List<SanPhamChienDich> sanPham) {}

    /** Sản phẩm đang bán để chọn đưa vào chiến dịch. */
    public record LuaChonSanPham(long id, String ten, String tenDanhMuc) {}

    private static final String COT = """

            c.id, c.name, c.banner_url, c.description, c.starts_at, c.ends_at, c.status_code,
            (SELECT COUNT(*) FROM campaign_products cp WHERE cp.campaign_id = c.id) AS so_san_pham
            """;

    private final JdbcClient jdbc;

    ChienDichRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<ChienDich> cuaShop(long shopId, String trangThai, String tuKhoa) {
        String pattern = tuKhoa == null ? null : "%" + tuKhoa + "%";
        return jdbc.sql("SELECT " + COT + """
                        FROM campaigns c
                        WHERE c.shop_id = ?
                          AND (? IS NULL OR c.status_code = ?)
                          AND (? IS NULL OR c.name LIKE ?)
                        ORDER BY c.starts_at DESC, c.id DESC""")
                .params(shopId, trangThai, trangThai, pattern, pattern)
                .query((rs, n) -> new ChienDich(rs.getLong("id"), rs.getString("name"), rs.getString("banner_url"),
                        rs.getString("description"), rs.getTimestamp("starts_at").toLocalDateTime(),
                        rs.getTimestamp("ends_at").toLocalDateTime(), rs.getString("status_code"),
                        rs.getInt("so_san_pham")))
                .list();
    }

    public Optional<ChienDich> motCuaShop(long shopId, long id) {
        return jdbc.sql("SELECT " + COT + " FROM campaigns c WHERE c.shop_id = ? AND c.id = ?")
                .params(shopId, id)
                .query((rs, n) -> new ChienDich(rs.getLong("id"), rs.getString("name"), rs.getString("banner_url"),
                        rs.getString("description"), rs.getTimestamp("starts_at").toLocalDateTime(),
                        rs.getTimestamp("ends_at").toLocalDateTime(), rs.getString("status_code"),
                        rs.getInt("so_san_pham")))
                .optional();
    }

    public List<SanPhamChienDich> sanPham(long campaignId) {
        return jdbc.sql("""
                        SELECT p.id, p.name, COALESCE(cat.name, '') AS ten_danh_muc, cp.sort_order
                        FROM campaign_products cp
                        JOIN products p ON p.id = cp.product_id
                        LEFT JOIN categories cat ON cat.id = p.category_id
                        WHERE cp.campaign_id = ?
                        ORDER BY cp.sort_order, p.name""")
                .param(campaignId)
                .query((rs, n) -> new SanPhamChienDich(rs.getLong("id"), rs.getString("name"),
                        rs.getString("ten_danh_muc"), rs.getInt("sort_order")))
                .list();
    }

    /** Sản phẩm còn đang bán của shop, cho ô chọn nhiều. */
    public List<LuaChonSanPham> sanPhamDangBan(long shopId) {
        return jdbc.sql("""
                        SELECT p.id, p.name, COALESCE(cat.name, '') AS ten_danh_muc
                        FROM products p LEFT JOIN categories cat ON cat.id = p.category_id
                        WHERE p.shop_id = ? AND p.status_code = 'on_sale'
                        ORDER BY cat.name, p.name""")
                .param(shopId)
                .query((rs, n) -> new LuaChonSanPham(rs.getLong("id"), rs.getString("name"),
                        rs.getString("ten_danh_muc")))
                .list();
    }

    public long insert(long shopId, String name, String banner, String description,
            LocalDateTime batDau, LocalDateTime ketThuc, String trangThai) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO campaigns (shop_id, name, banner_url, description, starts_at, ends_at, status_code)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""")
                .params(shopId, name, banner, description, batDau, ketThuc, trangThai).update(keys);
        return keys.getKey().longValue();
    }

    /** Sửa chiến dịch chưa kết thúc; trả 0 khi trạng thái vừa đổi. */
    public int update(long shopId, long id, String name, String banner, String description,
            LocalDateTime batDau, LocalDateTime ketThuc) {
        return jdbc.sql("""
                        UPDATE campaigns SET name = ?, banner_url = ?, description = ?, starts_at = ?, ends_at = ?
                        WHERE shop_id = ? AND id = ? AND status_code IN ('draft', 'active')""")
                .params(name, banner, description, batDau, ketThuc, shopId, id).update();
    }

    public int doiTrangThai(long shopId, long id, String tu, String den) {
        return jdbc.sql("UPDATE campaigns SET status_code = ? WHERE shop_id = ? AND id = ? AND status_code = ?")
                .params(den, shopId, id, tu).update();
    }

    /** Thay danh sách sản phẩm của chiến dịch trong cùng transaction. */
    public void thaySanPham(long campaignId, List<Long> productIds) {
        jdbc.sql("DELETE FROM campaign_products WHERE campaign_id = ?").param(campaignId).update();
        for (int i = 0; i < productIds.size(); i++) {
            jdbc.sql("INSERT INTO campaign_products (campaign_id, product_id, sort_order) VALUES (?, ?, ?)")
                    .params(campaignId, productIds.get(i), i + 1).update();
        }
    }
}

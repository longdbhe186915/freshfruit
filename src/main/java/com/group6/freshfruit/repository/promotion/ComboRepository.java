package com.group6.freshfruit.repository.promotion;

import com.group6.freshfruit.util.TextSearch;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Combo bán trọn gói (`combos`, `combo_items`).
 *
 * LUỒNG: ComboService -> ComboRepository -> combos, combo_items, order_items (đếm đơn đã phát sinh).
 * LƯU Ý KHI SỬA:
 * - Tên combo duy nhất trong shop (ràng buộc DB `(shop_id, name)`); service kiểm trước để trả 409 tiếng Việt.
 * - Sửa thành phần combo chỉ được khi CHƯA có đơn nào tham chiếu (`order_items.combo_id`). Đã có đơn thì
 *   phải ngừng bán combo cũ và tạo combo mới, nếu không hóa đơn cũ sẽ trỏ sang thành phần khác.
 * - `combo_items` không có khóa chính: xóa hết rồi chèn lại trong cùng transaction.
 */
@Repository
public class ComboRepository {

    /** Một dòng màn danh sách combo (record nội bộ dùng camelCase; JSON do `ComboDto` quyết định). */
    public record Combo(long id, String ten, String moTa, BigDecimal gia, String anh, String trangThai,
            int soThanhPhan, int daBan) {}

    /** Một thành phần combo, kèm thông tin hiển thị của biến thể. */
    public record ThanhPhan(long variantId, String sku, String tenSanPham, BigDecimal soLuong, String donVi,
            int soLuongTrongCombo) {}

    /** Combo kèm danh sách thành phần, dùng cho màn sửa. */
    public record ComboChiTiet(Combo combo, List<ThanhPhan> thanhPhan) {}

    /** Một biến thể đang bán để chọn làm thành phần combo, kèm giá hiện hành. */
    public record LuaChonBienThe(long id, String sku, String tenSanPham, String donVi, BigDecimal gia) {}

    private static final String COT = """

            c.id, c.name, c.description, c.price, c.image_url, c.status_code,
            (SELECT COUNT(*) FROM combo_items ci WHERE ci.combo_id = c.id) AS so_thanh_phan,
            (SELECT COUNT(*) FROM order_items oi WHERE oi.combo_id = c.id) AS da_ban
            """;

    private final JdbcClient jdbc;

    ComboRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Combo> cuaShop(long shopId, String trangThai, String tuKhoa) {
        return jdbc.sql("SELECT " + COT + """
                        FROM combos c
                        WHERE c.shop_id = ?
                          AND (? IS NULL OR c.status_code = ?)
                        ORDER BY c.id DESC""")
                .params(shopId, trangThai, trangThai)
                .query((rs, n) -> new Combo(rs.getLong("id"), rs.getString("name"), rs.getString("description"),
                        rs.getBigDecimal("price"), rs.getString("image_url"), rs.getString("status_code"),
                        rs.getInt("so_thanh_phan"), rs.getInt("da_ban")))
                .list().stream()
                .filter(c -> TextSearch.khop(c.ten(), tuKhoa))
                .toList();
    }

    /** Combo đang mở bán cho trang web khách; phải có ít nhất một thành phần. */
    public List<Combo> dangBan(long shopId) {
        return jdbc.sql("SELECT " + COT + """
                        FROM combos c
                        WHERE c.shop_id = ? AND c.status_code = 'active'
                          AND EXISTS (SELECT 1 FROM combo_items ci WHERE ci.combo_id = c.id)
                        ORDER BY c.id DESC""")
                .param(shopId)
                .query((rs, n) -> new Combo(rs.getLong("id"), rs.getString("name"), rs.getString("description"),
                        rs.getBigDecimal("price"), rs.getString("image_url"), rs.getString("status_code"),
                        rs.getInt("so_thanh_phan"), rs.getInt("da_ban")))
                .list();
    }

    public Optional<Combo> motCuaShop(long shopId, long id) {
        return jdbc.sql("SELECT " + COT + " FROM combos c WHERE c.shop_id = ? AND c.id = ?")
                .params(shopId, id)
                .query((rs, n) -> new Combo(rs.getLong("id"), rs.getString("name"), rs.getString("description"),
                        rs.getBigDecimal("price"), rs.getString("image_url"), rs.getString("status_code"),
                        rs.getInt("so_thanh_phan"), rs.getInt("da_ban")))
                .optional();
    }

    /** Combo đang mở bán theo id, dùng khi khách thêm vào giỏ. */
    public Optional<Combo> dangBanMot(long shopId, long id) {
        return jdbc.sql("SELECT " + COT + """
                        FROM combos c
                        WHERE c.shop_id = ? AND c.id = ? AND c.status_code = 'active'
                          AND EXISTS (SELECT 1 FROM combo_items ci WHERE ci.combo_id = c.id)""")
                .params(shopId, id)
                .query((rs, n) -> new Combo(rs.getLong("id"), rs.getString("name"), rs.getString("description"),
                        rs.getBigDecimal("price"), rs.getString("image_url"), rs.getString("status_code"),
                        rs.getInt("so_thanh_phan"), rs.getInt("da_ban")))
                .optional();
    }

    public List<ThanhPhan> thanhPhan(long comboId) {
        return jdbc.sql("""
                        SELECT ci.variant_id, v.sku, p.name AS ten_san_pham, v.quantity, wu.name AS don_vi,
                               ci.quantity AS so_luong_trong_combo
                        FROM combo_items ci
                        JOIN product_variants v ON v.id = ci.variant_id
                        JOIN products p ON p.id = v.product_id
                        JOIN weight_units wu ON wu.id = v.weight_unit_id
                        WHERE ci.combo_id = ?
                        ORDER BY p.name, v.sku""")
                .param(comboId)
                .query((rs, n) -> new ThanhPhan(rs.getLong("variant_id"), rs.getString("sku"),
                        rs.getString("ten_san_pham"), rs.getBigDecimal("quantity"), rs.getString("don_vi"),
                        rs.getInt("so_luong_trong_combo")))
                .list();
    }

    public Map<Long, List<ThanhPhan>> publicComponents(List<Long> comboIds) {
        if (comboIds.isEmpty()) return Map.of();
        var items = new HashMap<Long, List<ThanhPhan>>();
        jdbc.sql("""
                SELECT ci.combo_id, v.id, v.sku, p.name, v.quantity, wu.name AS unit, ci.quantity AS amount
                FROM combo_items ci
                JOIN product_variants v ON v.id = ci.variant_id
                JOIN products p ON p.id = v.product_id
                JOIN weight_units wu ON wu.id = v.weight_unit_id
                WHERE ci.combo_id IN (:ids)
                ORDER BY ci.combo_id, p.name, v.sku
                """).param("ids", comboIds).query(rs -> {
            items.computeIfAbsent(rs.getLong("combo_id"), id -> new ArrayList<>())
                    .add(new ThanhPhan(rs.getLong("id"), rs.getString("sku"), rs.getString("name"),
                            rs.getBigDecimal("quantity"), rs.getString("unit"), rs.getInt("amount")));
        });
        return items;
    }

    /** Biến thể đang bán (chưa ngừng) để chọn thành phần. */
    public List<LuaChonBienThe> bienTheDangBan(long shopId) {
        return jdbc.sql("""
                        SELECT v.id, v.sku, p.name AS ten_san_pham, wu.name AS don_vi, cp.price AS gia
                        FROM product_variants v
                        JOIN products p ON p.id = v.product_id
                        JOIN weight_units wu ON wu.id = v.weight_unit_id
                        JOIN v_current_prices cp ON cp.variant_id = v.id
                        WHERE v.status_code = 'on_sale' AND p.shop_id = ?
                        ORDER BY p.name, v.sku""")
                .param(shopId)
                .query((rs, n) -> new LuaChonBienThe(rs.getLong("id"), rs.getString("sku"),
                        rs.getString("ten_san_pham"), rs.getString("don_vi"), rs.getBigDecimal("gia")))
                .list();
    }

    public Optional<Long> findIdByName(long shopId, String name) {
        return jdbc.sql("SELECT id FROM combos WHERE shop_id = ? AND name = ?")
                .params(shopId, name).query(Long.class).optional();
    }

    public long insert(long shopId, String name, String description, BigDecimal price, String trangThai) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO combos (shop_id, name, description, price, status_code) VALUES (?, ?, ?, ?, ?)")
                .params(shopId, name, description, price, trangThai).update(keys);
        return keys.getKey().longValue();
    }

    /** Sửa thông tin combo; chỉ combo chưa ngừng bán. Trả 0 khi người khác vừa đổi trạng thái. */
    public int update(long shopId, long id, String name, String description, BigDecimal price) {
        return jdbc.sql("""
                        UPDATE combos SET name = ?, description = ?, price = ?
                        WHERE shop_id = ? AND id = ? AND status_code IN ('draft', 'active')""")
                .params(name, description, price, shopId, id).update();
    }

    public int updateImage(long shopId, long id, String imageUrl) {
        return jdbc.sql("""
                        UPDATE combos SET image_url = ?
                        WHERE shop_id = ? AND id = ? AND status_code IN ('draft', 'active')""")
                .params(imageUrl, shopId, id).update();
    }

    public int doiTrangThai(long shopId, long id, String tu, String den) {
        return jdbc.sql("UPDATE combos SET status_code = ? WHERE shop_id = ? AND id = ? AND status_code = ?")
                .params(den, shopId, id, tu).update();
    }

    /**
     * Thay toàn bộ thành phần trong cùng transaction. Gọi sau khi service đã kiểm "chưa có đơn nào".
     * `INSERT ... SELECT` để DB từ chối biến thể không tồn tại bằng khóa ngoại.
     */
    public void thayThanhPhan(long comboId, Map<Long, Integer> thanhPhan) {
        jdbc.sql("DELETE FROM combo_items WHERE combo_id = ?").param(comboId).update();
        thanhPhan.forEach((variantId, soLuong) -> jdbc.sql("""
                        INSERT INTO combo_items (combo_id, variant_id, quantity) VALUES (?, ?, ?)""")
                .params(comboId, variantId, soLuong).update());
    }
}

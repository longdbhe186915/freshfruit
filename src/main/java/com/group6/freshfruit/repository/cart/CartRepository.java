package com.group6.freshfruit.repository.cart;

import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.util.PromotionPricing;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Giỏ hàng (bảng carts, cart_items). Giỏ tài khoản theo `user_id` (hết hạn sau 30 ngày không dùng); giỏ tạm của khách
 * chưa đăng nhập theo `guest_token` (cookie ff_guest, hết hạn 7 ngày). Thao tác dòng đi theo `cart_id`.
 */
@Repository
public class CartRepository {

    /**
     * Số gói còn bán được của biến thể `v` (bí danh bảng product_variants): với mỗi lô đạt, chưa hết hạn của sản phẩm,
     * gói đã đóng còn rảnh cộng số gói đóng thêm được từ kg thô còn lại của lô (lô chưa có giá nhập thì không đóng thêm được).
     * Các biến thể cùng sản phẩm dùng chung kg thô nên cộng số bán được của chúng lại sẽ cao hơn thực tế.
     */
    public static String sellable(String v) {
        return """
            COALESCE((SELECT SUM(COALESCE(s.available, 0)
                                 + IF(lt.unit_cost_per_kg IS NULL, 0, FLOOR(fn_lot_raw_kg(lt.id) / (V.quantity * wu.factor_to_kg))))
                      FROM lots lt
                      JOIN weight_units wu ON wu.id = V.weight_unit_id
                      LEFT JOIN v_stock_by_lot_variant s ON s.lot_id = lt.id AND s.variant_id = V.id
                      WHERE lt.product_id = V.product_id AND lt.status_code = 'passed' AND lt.sales_paused = 0 AND lt.expires_on >= CURDATE()), 0)"""
                .replace("V.", v + ".");
    }

    public static final String CON_BAN = sellable("v");

    /** Số combo còn có thể bán: thành phần thiếu nhất quyết định, mỗi phần chia theo định lượng của combo. */
    public static final String CON_BAN_COMBO = """
            COALESCE((SELECT MIN(s.available DIV ci.quantity)
                      FROM combo_items ci
                      JOIN product_variants tv ON tv.id = ci.variant_id
                      JOIN products tp ON tp.id = tv.product_id
                      JOIN (SELECT sv.id AS variant_id, """ + sellable("sv") + """
 AS available FROM product_variants sv) s ON s.variant_id = ci.variant_id
                      WHERE ci.combo_id = c2.id AND ci.quantity > 0
                        AND tp.status_code = 'on_sale' AND tv.status_code = 'on_sale'), 0)""";

    private final JdbcClient jdbc;

    private final PromotionPricing pricing;

    public CartRepository(JdbcClient jdbc, PromotionPricing pricing) {
        this.pricing = pricing;
        this.jdbc = jdbc;
    }

    /** Lấy giỏ của khách, chưa có thì tạo. */
    public long cartId(long userId) {
        var id = jdbc.sql("SELECT id FROM carts WHERE user_id = ?").param(userId).query(Long.class).optional();
        if (id.isPresent()) {
            jdbc.sql("UPDATE carts SET expires_at = DATE_ADD(NOW(3), INTERVAL 30 DAY) WHERE id = ?").param(id.get()).update();
            return id.get();
        }
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO carts (user_id, expires_at) VALUES (?, DATE_ADD(NOW(3), INTERVAL 30 DAY))").param(userId).update(key);
        return key.getKey().longValue();
    }

    /** Dòng giỏ của tài khoản (OrderService dùng khi tính tiền, đặt đơn). */
    public List<Map<String, Object>> items(long userId) {
        return pricedItems("c.user_id = ?", userId);
    }

    /** Dòng của một giỏ bất kỳ (tài khoản hoặc giỏ tạm). */
    public List<Map<String, Object>> itemsOfCart(long cartId) {
        return pricedItems("c.id = ?", cartId);
    }

    private List<Map<String, Object>> pricedItems(String where, long id) {
        var rows = jdbc.sql(itemsSql(where)).param(id).query().listOfRows();
        applyPromotions(rows);
        return rows;
    }

    public void applyPromotions(List<Map<String, Object>> rows) {
        var now = pricing.now();
        for (var item : rows) {
            String schedule = (String) item.remove("promotion");
            if (schedule == null || item.get("combo_id") != null) continue;
            var price = pricing.quote((BigDecimal) item.get("gia_hien_tai"), schedule, now);
            if (price.original() != null) {
                item.put("gia_hien_tai", price.amount());
                item.put("gia_goc", price.original());
                item.put("ket_thuc_khuyen_mai", price.until());
            }
        }
    }

    private static String itemsSql(String where) {
        return """
                SELECT ci.id, v.id AS sku_id, c2.id AS combo_id, v.sku,
                       COALESCE(p.name, c2.name) AS ten,
                       (SELECT i.url FROM product_images i WHERE i.product_id = p.id ORDER BY i.is_primary DESC, i.id LIMIT 1) AS anh,
                       v.quantity AS so_luong_quy_cach, u.code AS don_vi, ci.quantity AS so_luong,
                       ci.unit_price_when_added AS gia_luc_them, promo.value_text AS promotion,
                       CASE WHEN ci.combo_id IS NOT NULL THEN c2.price ELSE cp.price END AS gia_hien_tai,
                       ((ci.combo_id IS NOT NULL AND c2.status_code = 'active')
                        OR (p.status_code = 'on_sale' AND v.status_code = 'on_sale' AND cp.price IS NOT NULL)) AS con_ban,
                       CASE WHEN ci.combo_id IS NOT NULL THEN
"""
                + CON_BAN_COMBO + """
                            ELSE
"""
                + CON_BAN + """
                        END AS ton_kha_dung
                FROM cart_items ci
                JOIN carts c ON c.id = ci.cart_id
                LEFT JOIN product_variants v ON v.id = ci.variant_id
                LEFT JOIN products p ON p.id = v.product_id
                LEFT JOIN combos c2 ON c2.id = ci.combo_id
                LEFT JOIN weight_units u ON u.id = v.weight_unit_id
                LEFT JOIN v_current_prices cp ON cp.variant_id = v.id
                """ + VariantPriceRepository.PROMOTION_JOIN + " WHERE " + where + " ORDER BY ci.id";
    }

    // ---------- Giỏ tạm (khách chưa đăng nhập) ----------

    /** Giỏ tạm còn hạn của mã cookie; rỗng nếu chưa có hoặc đã hết hạn. `now` (UTC) lấy từ bean Clock. */
    public Optional<Long> guestCartId(String token, LocalDateTime now) {
        return jdbc.sql("SELECT id FROM carts WHERE guest_token = ? AND expires_at > ?")
                .params(token, now).query(Long.class).optional();
    }

    /** Tạo giỏ tạm hoặc gia hạn tới `hetHan` nếu đã có (guest_token là UNIQUE). Trả id giỏ. */
    public long guestCart(String token, LocalDateTime hetHan) {
        jdbc.sql("""
                INSERT INTO carts (guest_token, expires_at) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE expires_at = ?""").params(token, hetHan, hetHan).update();
        return jdbc.sql("SELECT id FROM carts WHERE guest_token = ?").param(token).query(Long.class).single();
    }

    /** Giỏ tài khoản nếu đã có, không tạo (dùng trong transaction chỉ đọc). */
    public Optional<Long> userCartId(long userId) {
        return jdbc.sql("SELECT id FROM carts WHERE user_id = ?").param(userId).query(Long.class).optional();
    }

    /**
     * Khóa giỏ tài khoản tới hết transaction (đặt đơn): hai tab cùng đặt từ một giỏ thì tab sau chờ rồi thấy giỏ trống.
     * Khóa giỏ đi đầu để giữ thứ tự khóa; READ_COMMITTED (xem place) lo việc đọc dữ liệu mới.
     * Tìm theo email để khỏi đọc users trước; `OF c` chỉ khóa giỏ, không khóa dòng users.
     */
    public void khoaGio(String email) {
        jdbc.sql("SELECT c.id FROM carts c JOIN users u ON u.id = c.user_id WHERE u.email = ? FOR UPDATE OF c")
                .param(email).query(Long.class).optional();
    }

    /** Dòng thô để gộp: biến thể hoặc combo, số lượng, giá lúc thêm. */
    public List<Map<String, Object>> lines(long cartId) {
        return jdbc.sql("SELECT variant_id, combo_id, quantity, unit_price_when_added FROM cart_items WHERE cart_id = ? ORDER BY id")
                .param(cartId).query().listOfRows();
    }

    public int countLines(long cartId) {
        return jdbc.sql("SELECT COUNT(*) FROM cart_items WHERE cart_id = ?").param(cartId).query(Integer.class).single();
    }

    /** Xóa giỏ tạm cùng các dòng của nó. Chỉ xóa giỏ có guest_token, không đụng giỏ tài khoản. */
    public void deleteGuestCart(long cartId) {
        jdbc.sql("DELETE ci FROM cart_items ci JOIN carts c ON c.id = ci.cart_id WHERE c.id = ? AND c.guest_token IS NOT NULL")
                .param(cartId).update();
        jdbc.sql("DELETE FROM carts WHERE id = ? AND guest_token IS NOT NULL").param(cartId).update();
    }

    /** Biến thể đang bán kèm giá hiện hành; rỗng nếu ngừng bán hoặc chưa có giá. */
    public Optional<BigDecimal> sellingPrice(long variantId) {
        return jdbc.sql("""
                SELECT cp.price, promo.value_text FROM product_variants v JOIN products p ON p.id = v.product_id
                JOIN v_current_prices cp ON cp.variant_id = v.id
                """ + VariantPriceRepository.PROMOTION_JOIN + """
                WHERE v.id = ? AND v.status_code = 'on_sale' AND p.status_code = 'on_sale'""")
                .param(variantId).query((rs, n) -> pricing.quote(rs.getBigDecimal(1), rs.getString(2), pricing.now()).amount())
                .optional();
    }

    /** Same sellable formula as available(), fetched once for the entire management list. */
    public Map<Long, Long> availableByVariantIds(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return jdbc.sql("SELECT v.id AS variant_id, " + CON_BAN + " AS available FROM product_variants v WHERE v.id IN (:ids)")
                .param("ids", ids)
                .query((rs, n) -> Map.entry(rs.getLong("variant_id"), rs.getLong("available")))
                .list().stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public long available(long variantId) {
        return jdbc.sql("SELECT " + CON_BAN + " FROM product_variants v WHERE v.id = ?").param(variantId).query(Long.class).single();
    }

    /**
     * Mọi biến thể đang bán có giá của các sản phẩm chứa `skuIds` (dùng gợi ý đổi gói ở trang giỏ):
     * san_pham_id, sku_id, so_luong_quy_cach, don_vi, he_so_kg, gia (đã tính khuyến mãi), gia_goc (null nếu không khuyến mãi), ton_kha_dung.
     */
    public List<Map<String, Object>> bienTheCungSanPham(List<Long> skuIds) {
        if (skuIds.isEmpty()) return List.of();
        var rows = jdbc.sql("""
                SELECT v.product_id AS san_pham_id, v.id AS sku_id, v.quantity AS so_luong_quy_cach, u.code AS don_vi,
                       u.factor_to_kg AS he_so_kg, cp.price AS gia, promo.value_text AS promotion,
                """ + CON_BAN + """
                 AS ton_kha_dung
                FROM product_variants v JOIN products p ON p.id = v.product_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                JOIN v_current_prices cp ON cp.variant_id = v.id
                """ + VariantPriceRepository.PROMOTION_JOIN + """
                WHERE v.product_id IN (SELECT product_id FROM product_variants WHERE id IN (:ids))
                  AND v.status_code = 'on_sale' AND p.status_code = 'on_sale'""")
                .param("ids", skuIds).query().listOfRows();
        var now = pricing.now();
        for (var r : rows) {
            var price = pricing.quote((BigDecimal) r.get("gia"), (String) r.remove("promotion"), now);
            r.put("gia", price.amount());
            r.put("gia_goc", price.original());
        }
        return rows;
    }

    /** Khối lượng các dòng của giỏ, cùng dạng OrderRepository.khoiLuongGio() nhưng theo `cartId` (giỏ tạm cũng dùng được). */
    public List<Map<String, Object>> khoiLuongGio(long cartId) {
        return jdbc.sql("""
                SELECT ci.quantity AS so_luong_gio, 1 AS so_luong_moi_phan, v.quantity AS quy_cach, u.factor_to_kg AS he_so_kg
                FROM cart_items ci JOIN product_variants v ON v.id = ci.variant_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE ci.cart_id = ?
                UNION ALL
                SELECT ci.quantity, cb.quantity, v.quantity, u.factor_to_kg
                FROM cart_items ci JOIN combo_items cb ON cb.combo_id = ci.combo_id
                JOIN product_variants v ON v.id = cb.variant_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE ci.cart_id = ?""").params(cartId, cartId).query().listOfRows();
    }

    /** Số lượng hiện có của biến thể trong giỏ, 0 nếu chưa có. */
    public int quantityOf(long cartId, long variantId) {
        return jdbc.sql("SELECT COALESCE(SUM(quantity), 0) FROM cart_items WHERE cart_id = ? AND variant_id = ?")
                .params(cartId, variantId).query(Integer.class).single();
    }

    /** Số combo hiện có trong giỏ. */
    public int comboQuantityOf(long cartId, long comboId) {
        return jdbc.sql("SELECT COALESCE(SUM(quantity), 0) FROM cart_items WHERE cart_id = ? AND combo_id = ?")
                .params(cartId, comboId).query(Integer.class).single();
    }

    public void upsertCombo(long cartId, long comboId, int quantity, BigDecimal price) {
        int updated = jdbc.sql("UPDATE cart_items SET quantity = ? WHERE cart_id = ? AND combo_id = ?")
                .params(quantity, cartId, comboId).update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO cart_items (cart_id, combo_id, quantity, unit_price_when_added) VALUES (?, ?, ?, ?)")
                    .params(cartId, comboId, quantity, price).update();
        }
    }

    public void upsert(long cartId, long variantId, int quantity, BigDecimal price) {
        int updated = jdbc.sql("UPDATE cart_items SET quantity = ? WHERE cart_id = ? AND variant_id = ?")
                .params(quantity, cartId, variantId).update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO cart_items (cart_id, variant_id, quantity, unit_price_when_added) VALUES (?, ?, ?, ?)")
                    .params(cartId, variantId, quantity, price).update();
        }
    }

    /** Đổi số lượng một dòng của giỏ; trả 0 nếu dòng không thuộc giỏ. */
    public int setQuantity(long cartId, long itemId, int quantity) {
        return jdbc.sql("UPDATE cart_items SET quantity = ? WHERE id = ? AND cart_id = ?").params(quantity, itemId, cartId).update();
    }

    /** Cập nhật giá lúc thêm về giá hiện hành khi khách đã xem thông báo đổi giá. */
    public void refreshPrices(long cartId) {
        for (var item : itemsOfCart(cartId)) {
            var current = (BigDecimal) item.get("gia_hien_tai");
            if (item.get("sku_id") == null || current == null || current.compareTo((BigDecimal) item.get("gia_luc_them")) == 0) continue;
            jdbc.sql("UPDATE cart_items SET unit_price_when_added = ? WHERE cart_id = ? AND id = ?")
                    .params(current, cartId, item.get("id")).update();
        }
    }

    public int remove(long cartId, long itemId) {
        return jdbc.sql("DELETE FROM cart_items WHERE id = ? AND cart_id = ?").params(itemId, cartId).update();
    }

    public void clear(long cartId) {
        jdbc.sql("DELETE FROM cart_items WHERE cart_id = ?").param(cartId).update();
    }
}

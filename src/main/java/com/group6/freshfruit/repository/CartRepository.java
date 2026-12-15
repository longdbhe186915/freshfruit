package com.group6.freshfruit.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Giỏ hàng của khách đã đăng nhập (bảng carts, cart_items). Mỗi khách một giỏ, hết hạn sau 30 ngày không dùng. */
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
                      WHERE lt.product_id = V.product_id AND lt.status_code = 'passed' AND lt.expires_on >= CURDATE()), 0)"""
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

    CartRepository(JdbcClient jdbc) {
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

    public List<Map<String, Object>> items(long userId) {
        String sql = """
                SELECT ci.id, v.id AS sku_id, c2.id AS combo_id, v.sku,
                       COALESCE(p.name, c2.name) AS ten,
                       (SELECT i.url FROM product_images i WHERE i.product_id = p.id ORDER BY i.is_primary DESC, i.id LIMIT 1) AS anh,
                       v.quantity AS so_luong_quy_cach, u.code AS don_vi, ci.quantity AS so_luong,
                       ci.unit_price_when_added AS gia_luc_them,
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
                WHERE c.user_id = ? ORDER BY ci.id""";
        return jdbc.sql(sql).param(userId).query().listOfRows();
    }

    /** Biến thể đang bán kèm giá hiện hành; rỗng nếu ngừng bán hoặc chưa có giá. */
    public Optional<BigDecimal> sellingPrice(long variantId) {
        return jdbc.sql("""
                SELECT cp.price FROM product_variants v JOIN products p ON p.id = v.product_id
                JOIN v_current_prices cp ON cp.variant_id = v.id
                WHERE v.id = ? AND v.status_code = 'on_sale' AND p.status_code = 'on_sale'""")
                .param(variantId).query(BigDecimal.class).optional();
    }

    public long available(long variantId) {
        return jdbc.sql("SELECT " + CON_BAN + " FROM product_variants v WHERE v.id = ?").param(variantId).query(Long.class).single();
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

    /** Đổi số lượng một dòng của chính khách; trả 0 nếu dòng không thuộc khách. */
    public int setQuantity(long userId, long itemId, int quantity) {
        return jdbc.sql("""
                UPDATE cart_items ci JOIN carts c ON c.id = ci.cart_id
                SET ci.quantity = ? WHERE ci.id = ? AND c.user_id = ?""").params(quantity, itemId, userId).update();
    }

    /** Cập nhật giá lúc thêm về giá hiện hành khi khách đã xem thông báo đổi giá. */
    public void refreshPrices(long userId) {
        jdbc.sql("""
                UPDATE cart_items ci JOIN carts c ON c.id = ci.cart_id JOIN v_current_prices cp ON cp.variant_id = ci.variant_id
                SET ci.unit_price_when_added = cp.price WHERE c.user_id = ?""").param(userId).update();
    }

    public int remove(long userId, long itemId) {
        return jdbc.sql("DELETE ci FROM cart_items ci JOIN carts c ON c.id = ci.cart_id WHERE ci.id = ? AND c.user_id = ?")
                .params(itemId, userId).update();
    }

    public void clear(long cartId) {
        jdbc.sql("DELETE FROM cart_items WHERE cart_id = ?").param(cartId).update();
    }
}

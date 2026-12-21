package com.group6.freshfruit.repository.inventory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Sổ kho: phiếu kho (chỉ thêm, không sửa, không xóa) và tồn theo lô.
 * Tồn do view v_stock_by_lot_variant và hàm fn_lot_* của DB tính; code không giữ cột tồn.
 * Giờ lưu UTC, cộng 7 giờ khi hiển thị theo giờ Việt Nam (không có giờ mùa hè).
 */
@Repository
public class InventoryRepository {

    public record LoKho(long id, long productId, String status, BigDecimal costPerKg) {}

    public record BienTheKho(long productId, BigDecimal kgPerUnit) {}

    private final JdbcClient jdbc;

    InventoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<LoKho> lot(long lotId) {
        return jdbc.sql("SELECT id, product_id, status_code, unit_cost_per_kg FROM lots WHERE id = ?").param(lotId)
                .query((rs, n) -> new LoKho(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getBigDecimal(4))).optional();
    }

    public Optional<BienTheKho> variant(long variantId) {
        return jdbc.sql("""
                SELECT v.product_id, v.quantity * u.factor_to_kg FROM product_variants v
                JOIN weight_units u ON u.id = v.weight_unit_id WHERE v.id = ?""").param(variantId)
                .query((rs, n) -> new BienTheKho(rs.getLong(1), rs.getBigDecimal(2))).optional();
    }

    public BigDecimal rawKg(long lotId) {
        return jdbc.sql("SELECT fn_lot_raw_kg(?)").param(lotId).query(BigDecimal.class).single();
    }

    /** Lô đã quá hạn dùng mà sổ kho còn kg thô hoặc gói đã đóng. */
    public List<Long> expiredLotsWithStock() {
        return jdbc.sql("""
                SELECT lt.id FROM lots lt
                WHERE lt.expires_on < CURDATE()
                  AND (fn_lot_raw_kg(lt.id) > 0
                       OR EXISTS (SELECT 1 FROM v_stock_by_lot_variant s WHERE s.lot_id = lt.id AND s.on_hand > 0))
                ORDER BY lt.id""").query(Long.class).list();
    }

    /** Biến thể đang có gói đã đóng của lô. */
    public List<Long> packedVariants(long lotId) {
        return jdbc.sql("SELECT s.variant_id FROM v_stock_by_lot_variant s WHERE s.lot_id = ? AND s.on_hand > 0 ORDER BY s.variant_id")
                .param(lotId).query(Long.class).list();
    }

    public long onHand(long lotId, long variantId) {
        return jdbc.sql("SELECT fn_lot_on_hand(?, ?)").params(lotId, variantId).query(Long.class).single();
    }

    public long reserved(long lotId, long variantId) {
        return jdbc.sql("SELECT fn_lot_reserved(?, ?)").params(lotId, variantId).query(Long.class).single();
    }

    public long insertDoc(long shopId, String docNo, String type, String reason, long userId) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO stock_documents (shop_id, doc_no, doc_type_code, reason, created_by) VALUES (?, ?, ?, ?, ?)")
                .params(shopId, docNo, type, reason, userId).update(key);
        return key.getKey().longValue();
    }

    public long insertReturnDoc(long shopId,long orderId,String docNo,String reason,long actor) {
        var key=new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO stock_documents (shop_id,order_id,doc_no,doc_type_code,reason,created_by) VALUES (?,?,?,'return_in',?,?)")
                .params(shopId,orderId,docNo,reason,actor).update(key);
        return key.getKey().longValue();
    }
    public void restoreDepleted(long id){jdbc.sql("UPDATE lots SET status_code='passed' WHERE id=? AND status_code='depleted'").param(id).update();}

    public void insertLine(long docId, long lotId, Long variantId, int quantityDelta, BigDecimal kgDelta, BigDecimal cost) {
        jdbc.sql("""
                INSERT INTO stock_document_lines (document_id, lot_id, variant_id, quantity_delta, kg_delta, unit_cost_snapshot)
                VALUES (?, ?, ?, ?, ?, ?)""").params(docId, lotId, variantId, quantityDelta, kgDelta, cost).update();
    }

    public List<Map<String, Object>> docs() {
        return jdbc.sql("""
                SELECT d.id, d.doc_no AS ma, d.doc_type_code AS loai,
                       DATE_FORMAT(DATE_ADD(d.created_at, INTERVAL 7 HOUR), '%Y-%m-%dT%H:%i:%s') AS ngay, u.full_name AS nguoi_lap
                FROM stock_documents d JOIN users u ON u.id = d.created_by ORDER BY d.id DESC""").query().listOfRows();
    }

    public Optional<Map<String, Object>> doc(long id) {
        return jdbc.sql("""
                SELECT d.id, d.doc_no AS ma, d.doc_type_code AS loai, d.reason AS ly_do,
                       DATE_FORMAT(DATE_ADD(d.created_at, INTERVAL 7 HOUR), '%Y-%m-%dT%H:%i:%s') AS ngay, u.full_name AS nguoi_lap
                FROM stock_documents d JOIN users u ON u.id = d.created_by WHERE d.id = ?""")
                .param(id).query().listOfRows().stream().findFirst();
    }

    public List<Map<String, Object>> docLines(long docId) {
        return jdbc.sql("""
                SELECT v.sku, lt.lot_code AS ma_lo, NULLIF(l.quantity_delta, 0) AS so_luong, NULLIF(l.kg_delta, 0) AS khoi_luong_kg
                FROM stock_document_lines l JOIN lots lt ON lt.id = l.lot_id
                LEFT JOIN product_variants v ON v.id = l.variant_id WHERE l.document_id = ? ORDER BY l.id""")
                .param(docId).query().listOfRows();
    }

    /**
     * Tổng kho của từng sản phẩm tính bằng kg: phần chưa đóng gói (fn_lot_raw_kg) cộng các gói đã đóng (thực tế × kg mỗi gói),
     * chỉ các lô đạt, chưa khóa. Ngưỡng cảnh báo do chủ shop nhập tay cho từng sản phẩm, lưu ở app_settings
     * khóa `low_stock_kg_product_{id}`; chưa nhập thì không cảnh báo (nguong_kg NULL).
     */
    private static final String PRODUCT_STOCK = """
            (SELECT x.*, (x.nguong_kg IS NOT NULL AND x.tong_kg <= x.nguong_kg) AS ton_thap FROM (
                SELECT p.id AS product_id, p.name AS ten_san_pham,
                       COALESCE(raw.kg, 0) + COALESCE(packed.kg, 0) AS tong_kg,
                       CAST(a.value_text AS DECIMAL(12,3)) AS nguong_kg
                FROM products p
                LEFT JOIN (SELECT product_id, SUM(fn_lot_raw_kg(id)) AS kg FROM lots WHERE status_code = 'passed' GROUP BY product_id) raw
                       ON raw.product_id = p.id
                LEFT JOIN (SELECT lt.product_id, SUM(s.on_hand * v.quantity * u.factor_to_kg) AS kg
                           FROM v_stock_by_lot_variant s
                           JOIN lots lt ON lt.id = s.lot_id AND lt.status_code = 'passed'
                           JOIN product_variants v ON v.id = s.variant_id
                           JOIN weight_units u ON u.id = v.weight_unit_id GROUP BY lt.product_id) packed
                       ON packed.product_id = p.id
                LEFT JOIN app_settings a ON a.shop_id = p.shop_id AND a.setting_key = CONCAT('low_stock_kg_product_', p.id)
                       AND a.value_text REGEXP '^[0-9]+([.][0-9]+)?$') x)""";

    public List<Map<String, Object>> productStock() {
        return jdbc.sql("SELECT * FROM " + PRODUCT_STOCK + " ps ORDER BY ps.ten_san_pham").query().listOfRows();
    }

    public Optional<Long> productShop(long productId) {
        return jdbc.sql("SELECT shop_id FROM products WHERE id = ?").param(productId).query(Long.class).optional();
    }

    /** Ghi ngưỡng (kg) của một sản phẩm; null là bỏ ngưỡng, sản phẩm đó không còn bị cảnh báo. Xóa đúng một dòng. */
    public void saveLowStockKg(long shopId, long productId, BigDecimal kg) {
        String key = "low_stock_kg_product_" + productId;
        if (kg == null) {
            jdbc.sql("DELETE FROM app_settings WHERE shop_id = ? AND setting_key = ?").params(shopId, key).update();
            return;
        }
        jdbc.sql("""
                INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                VALUES (?, ?, ?, 'decimal', 'Ngưỡng cảnh báo tồn thấp của sản phẩm (kg)')
                ON DUPLICATE KEY UPDATE value_text = ?""")
                .params(shopId, key, kg.toPlainString(), kg.toPlainString()).update();
    }

    public List<Map<String, Object>> stock() {
        return jdbc.sql("""
                SELECT v.id AS sku_id, v.sku, v.quantity AS so_luong, u.code AS don_vi, v.quantity * u.factor_to_kg AS kg_moi_goi, p.name AS ten_san_pham, lt.id AS lo_id, lt.lot_code AS ma_lo,
                       s.on_hand AS thuc_te, s.reserved AS dang_giu, ps.ton_thap AS ton_thap
                FROM v_stock_by_lot_variant s
                JOIN product_variants v ON v.id = s.variant_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                JOIN lots lt ON lt.id = s.lot_id
                JOIN products p ON p.id = lt.product_id
                JOIN """ + PRODUCT_STOCK + """
                 ps ON ps.product_id = p.id
                ORDER BY lt.id DESC, v.id""").query().listOfRows();
    }

    private static final String DELIVERED = " o.status_code IN ('delivered', 'completed')";

    public Optional<Map<String, Object>> productStockOf(long productId) {
        return jdbc.sql("SELECT * FROM " + PRODUCT_STOCK + " ps WHERE ps.product_id = ?").param(productId).query().listOfRows().stream().findFirst();
    }

    /** Kg thực tế và kg đang giữ của từng lô: kg thô chưa đóng gói cộng các gói đã đóng quy ra kg. */
    public List<Map<String, Object>> lotKg(long productId) {
        return jdbc.sql("""
                SELECT lt.id, fn_lot_raw_kg(lt.id) + COALESCE(pk.on_hand_kg, 0) AS thuc_te_kg, COALESCE(pk.reserved_kg, 0) AS dang_giu_kg
                FROM lots lt LEFT JOIN (
                    SELECT s.lot_id, SUM(s.on_hand * v.quantity * u.factor_to_kg) AS on_hand_kg, SUM(s.reserved * v.quantity * u.factor_to_kg) AS reserved_kg
                    FROM v_stock_by_lot_variant s JOIN product_variants v ON v.id = s.variant_id
                    JOIN weight_units u ON u.id = v.weight_unit_id GROUP BY s.lot_id) pk ON pk.lot_id = lt.id
                WHERE lt.product_id = ? ORDER BY lt.id""").param(productId).query().listOfRows();
    }

    /** Mỗi biến thể: giá bán hiện hành và số gói, doanh thu, giá vốn của dòng đơn đã giao (đơn delivered/completed). */
    public List<Map<String, Object>> variantSales(long productId) {
        return jdbc.sql("""
                SELECT v.id, v.sku, v.quantity AS so_luong, u.code AS don_vi, v.quantity * u.factor_to_kg AS kg_moi_goi,
                       (v.status_code = 'on_sale') AS dang_ban, cp.price AS gia_ban,
                       COALESCE((SELECT SUM(oi.quantity) FROM order_items oi JOIN orders o ON o.id = oi.order_id
                                  WHERE oi.variant_id = v.id AND """ + DELIVERED + """
                       ), 0) AS da_ban,
                       COALESCE((SELECT SUM(oi.net_paid_snapshot) FROM order_items oi JOIN orders o ON o.id = oi.order_id
                                  WHERE oi.variant_id = v.id AND """ + DELIVERED + """
                       ), 0) AS doanh_thu,
                       COALESCE((SELECT SUM(-l.quantity_delta * (""" + StockCostReconciliation.COST_SQL + """
                                  )) FROM stock_documents d JOIN stock_document_lines l ON l.document_id = d.id
                                  JOIN lots lt ON lt.id = l.lot_id JOIN orders o ON o.id = d.order_id
                                  WHERE l.variant_id = v.id AND d.doc_type_code = 'issue' AND l.quantity_delta < 0 AND """ + DELIVERED + """
                       ), 0) AS gia_von
                FROM product_variants v JOIN weight_units u ON u.id = v.weight_unit_id
                LEFT JOIN v_current_prices cp ON cp.variant_id = v.id
                WHERE v.product_id = ? ORDER BY v.id""").param(productId).query().listOfRows();
    }

    /** Mỗi cặp (biến thể, lô) của sản phẩm: tồn, đang giữ và số gói đã giao từ lô đó, tính bằng gói. */
    public List<Map<String, Object>> variantLots(long productId) {
        return jdbc.sql("""
                SELECT s.variant_id, lt.id AS lo_id, lt.lot_code AS ma_lo, DATE_FORMAT(lt.expires_on, '%Y-%m-%d') AS han_dung,
                       s.on_hand AS ton, s.reserved AS dang_giu,
                       COALESCE((SELECT -SUM(l.quantity_delta) FROM stock_document_lines l JOIN stock_documents d ON d.id = l.document_id
                                  JOIN orders o ON o.id = d.order_id
                                  WHERE l.lot_id = lt.id AND l.variant_id = s.variant_id AND d.doc_type_code = 'issue' AND """ + DELIVERED + """
                       ), 0) AS da_ban
                FROM v_stock_by_lot_variant s JOIN lots lt ON lt.id = s.lot_id JOIN product_variants v ON v.id = s.variant_id
                WHERE v.product_id = ? ORDER BY lt.expires_on, lt.id, s.variant_id""").param(productId).query().listOfRows();
    }

    /** sku_ton_thap giữ tên khóa cũ cho màn tổng quan, nhưng nay đếm sản phẩm vượt ngưỡng do chủ shop đặt. */
    public Map<String, Object> overview() {
        return jdbc.sql("""
                SELECT (SELECT COUNT(*) FROM """ + PRODUCT_STOCK + """
                 q WHERE q.ton_thap) AS sku_ton_thap,
                       (SELECT COUNT(*) FROM v_expiring_lots) AS lo_sap_het_han,
                       (SELECT COUNT(*) FROM orders WHERE status_code IN ('confirmed', 'picking')) AS don_cho_xuat""")
                .query().singleRow();
    }
}

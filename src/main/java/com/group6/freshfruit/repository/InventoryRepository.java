package com.group6.freshfruit.repository;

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

    public List<Map<String, Object>> stock() {
        return jdbc.sql("""
                SELECT v.id AS sku_id, v.sku, v.quantity AS so_luong, u.code AS don_vi, p.name AS ten_san_pham, lt.id AS lo_id, lt.lot_code AS ma_lo,
                       s.on_hand AS thuc_te, s.reserved AS dang_giu,
                       (s.available <= fn_setting_int(lt.shop_id, 'low_stock_threshold')) AS ton_thap
                FROM v_stock_by_lot_variant s
                JOIN product_variants v ON v.id = s.variant_id
                JOIN weight_units u ON u.id = v.weight_unit_id
                JOIN lots lt ON lt.id = s.lot_id
                JOIN products p ON p.id = lt.product_id
                ORDER BY lt.id DESC, v.id""").query().listOfRows();
    }

    public Map<String, Object> overview() {
        return jdbc.sql("""
                SELECT (SELECT COUNT(*) FROM v_low_stock) AS sku_ton_thap,
                       (SELECT COUNT(*) FROM v_expiring_lots) AS lo_sap_het_han,
                       (SELECT COUNT(*) FROM orders WHERE status_code IN ('confirmed', 'picking')) AS don_cho_xuat""")
                .query().singleRow();
    }
}

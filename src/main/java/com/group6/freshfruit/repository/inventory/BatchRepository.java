package com.group6.freshfruit.repository.inventory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Lô hàng. Cột kết quả đặt tên đúng JSON mà static/js/shared/lo.js đọc. */
@Repository
public class BatchRepository {

    /** Một câu dùng cho cả danh sách lẫn chi tiết; kg đã đóng tính từ phiếu đóng gói. */
    private static final String SELECT = """
            SELECT lt.id, lt.lot_code AS ma_lo, p.name AS ten_san_pham, lt.product_id,
                   (SELECT i.url FROM product_images i WHERE i.product_id=p.id ORDER BY i.is_primary DESC,i.id LIMIT 1) AS anh_dai_dien,
                   CASE WHEN lt.source_code='harvested' AND lt.is_public_trace=1 AND lt.status_code='passed'
                         AND lt.accepted_kg>0 AND lt.expires_on>=CURDATE() AND lt.qr_code IS NOT NULL
                         AND EXISTS (SELECT 1 FROM harvests h JOIN handovers b ON b.harvest_id=h.id
                                     WHERE h.lot_id=lt.id AND b.received_kg>0 AND b.handed_at IS NOT NULL)
                        THEN lt.qr_code ELSE '' END AS qr_code,
                   IF(lt.source_code = 'harvested', 'thu_hoach', 'mua_ngoai') AS nguon,
                   (SELECT s.name FROM purchase_receipt_lines pl JOIN purchase_receipts pr ON pr.id = pl.receipt_id
                      JOIN suppliers s ON s.id = pr.supplier_id WHERE pl.id = lt.purchase_line_id) AS ten_nguon,
                   DATE_FORMAT(lt.harvested_on, '%Y-%m-%d') AS ngay_thu_hoach, DATE_FORMAT(lt.expires_on, '%Y-%m-%d') AS han_dung,
                   lt.accepted_kg AS kg_dat, lt.unit_cost_per_kg AS gia_nhap_kg,
                   COALESCE((SELECT SUM(sl.kg_delta) FROM stock_document_lines sl JOIN stock_documents d ON d.id = sl.document_id
                              WHERE sl.lot_id = lt.id AND d.doc_type_code = 'packing'), 0) AS kg_da_dong,
                   fn_lot_raw_kg(lt.id) AS kg_con,
                   COALESCE((SELECT -SUM(sl.quantity_delta * v.quantity * wu.factor_to_kg) FROM stock_document_lines sl
                              JOIN stock_documents d ON d.id = sl.document_id
                              JOIN product_variants v ON v.id = sl.variant_id JOIN weight_units wu ON wu.id = v.weight_unit_id
                              WHERE sl.lot_id = lt.id AND d.doc_type_code IN ('issue', 'return_in')), 0) AS kg_da_ban,
                   (lt.status_code = 'passed') AS dat,
                   (lt.status_code <> 'locked' AND lt.expires_on >= CURDATE()
                      AND DATEDIFF(lt.expires_on, CURDATE()) <= fn_setting_int(lt.shop_id, 'expiry_warning_days')) AS sap_het_han,
                   (lt.expires_on < CURDATE()
                      AND EXISTS (SELECT 1 FROM v_stock_by_lot_variant s WHERE s.lot_id = lt.id AND s.on_hand > 0)) AS can_huy,
                   (lt.status_code = 'locked') AS bi_khoa, (lt.sales_paused = 1) AS tam_dung,
                   DATE_FORMAT(DATE_ADD(lt.locked_at, INTERVAL 7 HOUR), '%Y-%m-%d') AS ngay_khoa
            FROM lots lt JOIN products p ON p.id = lt.product_id""";

    private final JdbcClient jdbc;

    BatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Mọi lô, mới nhất trước. */
    public List<Map<String, Object>> list() {
        return jdbc.sql(SELECT + " ORDER BY lt.id DESC").query().listOfRows();
    }

    /** Một lô theo id; rỗng nếu không có. */
    public Optional<Map<String, Object>> find(long id) {
        return jdbc.sql(SELECT + " WHERE lt.id = ?").param(id).query().listOfRows().stream().findFirst();
    }

    /** Biến thể đang bán, kèm kg mỗi đơn vị, để chọn SKU khi đóng gói và in tem. */
    public List<Map<String, Object>> sellingVariants() {
        return jdbc.sql("""
                SELECT v.id, v.sku, v.product_id, v.quantity * u.factor_to_kg AS kg_moi_don_vi
                FROM product_variants v JOIN weight_units u ON u.id = v.weight_unit_id
                WHERE v.status_code = 'on_sale' ORDER BY v.id""").query().listOfRows();
    }

    /** Chỉ lô thu hoạch chưa có giá nhập mới nhập được; trigger DB cấm đổi giá đã có. */
    public int setCost(long lotId, BigDecimal cost) {
        return jdbc.sql("""
                UPDATE lots SET unit_cost_per_kg = ?
                WHERE id = ? AND source_code = 'harvested' AND unit_cost_per_kg IS NULL""")
                .params(cost, lotId).update();
    }

    /** Bật/tắt tạm dừng bán của lô còn dùng được; lô đã khóa hay hết hàng không đổi (trả 0). Không đụng hạn dùng hay tồn. */
    public int setSalesPaused(long lotId, boolean paused) {
        return jdbc.sql("UPDATE lots SET sales_paused = ? WHERE id = ? AND status_code IN ('pending_qc', 'passed')").params(paused, lotId).update();
    }

    /** Khóa lô có hạn dùng trước hôm nay (theo ngày của DB) mà đang chờ kiểm hoặc đạt; trả số lô bị khóa. */
    public int lockExpired() {
        return jdbc.sql("""
                UPDATE lots SET status_code = 'locked', locked_at = NOW(3)
                WHERE expires_on < CURDATE() AND status_code IN ('pending_qc', 'passed')""").update();
    }
}

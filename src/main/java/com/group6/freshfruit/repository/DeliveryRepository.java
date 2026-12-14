package com.group6.freshfruit.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Hàng đợi xuất kho, vận đơn (shipments) và các lần giao (delivery_attempts). Trigger DB kiểm trạng thái và bằng chứng giao. */
@Repository
public class DeliveryRepository {

    private static final String SHIPMENT = """
            SELECT s.id, s.tracking_no AS ma_van_don, s.status_code AS trang_thai, o.id AS don_id, o.order_no AS ma_don,
                   o.ship_to_name AS nguoi_nhan, o.ship_to_phone AS sdt, o.ship_to_line AS dia_chi, z.name AS ten_vung,
                   o.delivery_date AS ngay_giao, o.payment_method_code AS phuong_thuc, o.payment_status_code AS thanh_toan,
                   t.total AS tong_tien, s.delivery_staff_id AS nhan_vien_id, u.full_name AS nhan_vien,
                   (SELECT COUNT(*) FROM delivery_attempts a WHERE a.shipment_id = s.id) AS so_lan_giao
            FROM shipments s JOIN orders o ON o.id = s.order_id JOIN v_order_totals t ON t.order_id = o.id
            JOIN delivery_zones z ON z.id = o.zone_id LEFT JOIN users u ON u.id = s.delivery_staff_id""";

    private final JdbcClient jdbc;

    DeliveryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- Xuất kho ----------

    /** Đơn đã duyệt chờ kho, giao sớm xếp trước. */
    public List<Map<String, Object>> exportQueue() {
        return jdbc.sql("""
                SELECT o.id AS don_id, o.order_no AS ma_don, u.full_name AS khach, o.delivery_date AS ngay_giao,
                       (SELECT COUNT(*) FROM order_items oi WHERE oi.order_id = o.id) AS so_dong
                FROM orders o LEFT JOIN users u ON u.id = o.user_id
                WHERE o.status_code = 'confirmed' ORDER BY o.delivery_date, o.id""").query().listOfRows();
    }

    /** Dòng cần nhặt: phần đang giữ của đơn theo lô và SKU. */
    public List<Map<String, Object>> pickLines(long orderId) {
        return jdbc.sql("""
                SELECT l.lot_id AS lo_id, v.sku, p.name AS ten_san_pham, lt.lot_code AS ma_lo,
                       DATE_FORMAT(lt.expires_on, '%Y-%m-%d') AS han_dung, SUM(l.quantity_delta) AS so_luong
                FROM stock_document_lines l JOIN stock_documents d ON d.id = l.document_id
                JOIN lots lt ON lt.id = l.lot_id JOIN product_variants v ON v.id = l.variant_id JOIN products p ON p.id = v.product_id
                WHERE d.order_id = ? AND d.doc_type_code IN ('reserve', 'release', 'issue')
                GROUP BY l.lot_id, l.variant_id, v.sku, p.name, lt.lot_code, lt.expires_on HAVING SUM(l.quantity_delta) > 0
                ORDER BY p.name, lt.expires_on""").param(orderId).query().listOfRows();
    }

    public Optional<String> lotQr(long lotId) {
        return jdbc.sql("SELECT qr_code FROM lots WHERE id = ?").param(lotId).query(String.class).optional();
    }

    // ---------- Vận đơn ----------

    public long insertShipment(long orderId, String trackingNo) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO shipments (order_id, tracking_no, status_code) VALUES (?, ?, 'created')").params(orderId, trackingNo).update(keys);
        return keys.getKey().longValue();
    }

    public List<Map<String, Object>> shipments(String status, Long staffId) {
        return jdbc.sql(SHIPMENT + " WHERE (? IS NULL OR s.status_code = ?) AND (? IS NULL OR s.delivery_staff_id = ?) ORDER BY o.delivery_date, s.id")
                .params(status, status, staffId, staffId).query().listOfRows();
    }

    public Optional<Map<String, Object>> shipment(long id) {
        return jdbc.sql(SHIPMENT + " WHERE s.id = ?").param(id).query().listOfRows().stream().findFirst();
    }

    public List<Map<String, Object>> deliveryStaff() {
        return jdbc.sql("""
                SELECT u.id, u.full_name AS ten FROM users u JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'delivery_staff' AND u.status_code = 'active' ORDER BY u.full_name""").query().listOfRows();
    }

    public boolean isDeliveryStaff(long userId) {
        return deliveryStaff().stream().anyMatch(s -> ((Number) s.get("id")).longValue() == userId);
    }

    /** Đổi trạng thái vận đơn nếu đang ở trạng thái cũ; trả 0 khi đã bị đổi. Trigger DB chặn đổi trạng thái sai. */
    public int moveShipment(long id, String from, String to) {
        return jdbc.sql("UPDATE shipments SET status_code = ? WHERE id = ? AND status_code = ?").params(to, id, from).update();
    }

    public void assign(long id, long staffId) {
        jdbc.sql("UPDATE shipments SET delivery_staff_id = ?, assigned_at = NOW(3) WHERE id = ?").params(staffId, id).update();
    }

    public void markHandedOver(long id) {
        jdbc.sql("UPDATE shipments SET handed_over_at = COALESCE(handed_over_at, NOW(3)) WHERE id = ?").param(id).update();
    }

    // ---------- Lần giao ----------

    public void startAttempt(long shipmentId, long staffId) {
        jdbc.sql("""
                INSERT INTO delivery_attempts (shipment_id, attempt_no, started_at, delivery_staff_id)
                SELECT ?, COALESCE(MAX(attempt_no), 0) + 1, NOW(3), ? FROM delivery_attempts WHERE shipment_id = ?""")
                .params(shipmentId, staffId, shipmentId).update();
    }

    /** Ghi kết quả lần giao đang mở (chưa có kết quả). Trigger DB đòi ảnh khi thành công, lý do khi thất bại. */
    public int finishAttempt(long shipmentId, String result, String failure, BigDecimal cod, String photosJson, String note) {
        return jdbc.sql("""
                UPDATE delivery_attempts SET ended_at = NOW(3), result_code = ?, failure_reason_code = ?, cod_collected = ?,
                       proof_photos = CAST(? AS JSON), note = ?
                WHERE shipment_id = ? AND result_code IS NULL""").params(result, failure, cod, photosJson, note, shipmentId).update();
    }
}

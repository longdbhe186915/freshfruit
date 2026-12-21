package com.group6.freshfruit.repository.delivery;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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
                   DATE_FORMAT(o.created_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ngay_dat,
                   t.total AS tong_tien, s.delivery_staff_id AS nhan_vien_id, u.full_name AS nhan_vien,
                   DATE_FORMAT(s.assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS phan_cong_luc,
                   DATE_FORMAT(s.handed_over_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ban_giao_luc,
                   DATE_FORMAT(s.rescheduled_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS hen_lai_luc,
                   (SELECT a.failure_reason_code FROM delivery_attempts a WHERE a.shipment_id = s.id
                    ORDER BY a.attempt_no DESC LIMIT 1) AS ly_do_that_bai,
                   rr.yeu_cau_hoan_ly_do, rr.yeu_cau_hoan_boi, rr.yeu_cau_hoan_luc,
                   (SELECT COUNT(*) FROM delivery_attempts a WHERE a.shipment_id = s.id) AS so_lan_giao
            FROM shipments s JOIN orders o ON o.id = s.order_id JOIN v_order_totals t ON t.order_id = o.id
            JOIN delivery_zones z ON z.id = o.zone_id LEFT JOIN users u ON u.id = s.delivery_staff_id
            LEFT JOIN (
                SELECT JSON_EXTRACT(n.payload, '$.shipment_id') AS shipment_id,
                       n.user_id,
                       JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.ly_do')) AS yeu_cau_hoan_ly_do,
                       JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.nguoi_yeu_cau')) AS yeu_cau_hoan_boi,
                       DATE_FORMAT(n.created_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS yeu_cau_hoan_luc
                FROM notifications n
                WHERE n.type_code = 'order_status'
                  AND JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.event')) = 'delivery_return_requested'
                  AND NOT EXISTS (
                      SELECT 1 FROM notifications n2
                      WHERE n2.type_code = 'order_status'
                        AND JSON_UNQUOTE(JSON_EXTRACT(n2.payload, '$.event')) = 'delivery_return_requested'
                        AND JSON_EXTRACT(n2.payload, '$.shipment_id') = JSON_EXTRACT(n.payload, '$.shipment_id')
                        AND n2.id > n.id
                  )
            ) rr ON rr.shipment_id = s.id AND rr.user_id = s.delivery_staff_id""";

    private final JdbcClient jdbc;

    DeliveryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- Xuất kho ----------

    /** Đơn đã duyệt chờ kho, đơn mới đặt xếp trước. */
    public List<Map<String, Object>> exportQueue() {
        return jdbc.sql("""
                SELECT o.id AS don_id, o.order_no AS ma_don, u.full_name AS khach, o.delivery_date AS ngay_giao,
                       DATE_FORMAT(o.created_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ngay_dat,
                       o.ship_to_name AS nguoi_nhan,o.ship_to_phone AS sdt,o.ship_to_line AS dia_chi,
                       z.name AS ten_vung,o.payment_method_code AS phuong_thuc,t.total AS tong_tien,
                       (SELECT COUNT(*) FROM order_items oi WHERE oi.order_id = o.id) AS so_dong
                FROM orders o LEFT JOIN users u ON u.id = o.user_id
                LEFT JOIN delivery_zones z ON z.id=o.zone_id JOIN v_order_totals t ON t.order_id=o.id
                WHERE o.status_code = 'confirmed' ORDER BY o.created_at DESC,o.id DESC""").query().listOfRows();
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
        return jdbc.sql(SHIPMENT + " WHERE (? IS NULL OR s.status_code = ?) AND (? IS NULL OR s.delivery_staff_id = ?) ORDER BY o.created_at DESC,o.id DESC,s.id DESC")
                .params(status, status, staffId, staffId).query().listOfRows();
    }

    public Optional<Map<String, Object>> shipment(long id) {
        return jdbc.sql(SHIPMENT + " WHERE s.id = ?").param(id).query().listOfRows().stream().findFirst();
    }

    /** Kiểm phân công ngay trong truy vấn; không đọc dữ liệu của người giao khác. */
    public Optional<Map<String, Object>> shipmentForStaff(long id, long staffId) {
        return jdbc.sql(SHIPMENT + " WHERE s.id = ? AND s.delivery_staff_id = ?")
                .params(id, staffId).query().listOfRows().stream().findFirst();
    }

    public Map<String, Object> milestones(long id) {
        return jdbc.sql("""
                SELECT o.status_code AS trang_thai_don,
                       TIME_FORMAT(sl.start_time, '%H:%i') AS khung_tu, TIME_FORMAT(sl.end_time, '%H:%i') AS khung_den,
                       DATE_FORMAT(s.assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS phan_cong_luc,
                       DATE_FORMAT(s.handed_over_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ban_giao_luc,
                       DATE_FORMAT(s.rescheduled_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS hen_lai_luc,
                       DATE_FORMAT(s.returned_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS hoan_kho_luc
                FROM shipments s JOIN orders o ON o.id=s.order_id
                LEFT JOIN delivery_slots sl ON sl.id=o.slot_id WHERE s.id=?
                """).param(id).query().singleRow();
    }

    public Map<String,Object> returnReceipt(long id) {
        return jdbc.sql("""
            SELECT DATE_FORMAT(r.received_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS nhan_hoan_luc,
                   u.full_name AS nhan_hoan_boi,r.note AS nhan_hoan_ghi_chu,CAST(r.line_details AS CHAR) AS bien_ban_dong
            FROM shipment_returns r JOIN users u ON u.id=r.received_by WHERE r.shipment_id=?
            """).param(id).query().listOfRows().stream().findFirst().orElseGet(Map::of);
    }

    public List<Map<String, Object>> shipmentItems(long id) {
        return jdbc.sql("""
                SELECT oi.id, COALESCE(p.name,c.name) AS ten, v.sku, oi.quantity AS so_luong,
                       v.quantity AS quy_cach, u.code AS don_vi, oi.unit_price_snapshot AS don_gia,
                       oi.net_paid_snapshot AS thuc_tra, (oi.combo_id IS NOT NULL) AS la_combo
                FROM shipments s JOIN order_items oi ON oi.order_id=s.order_id
                LEFT JOIN product_variants v ON v.id=oi.variant_id LEFT JOIN products p ON p.id=v.product_id
                LEFT JOIN weight_units u ON u.id=v.weight_unit_id LEFT JOIN combos c ON c.id=oi.combo_id
                WHERE s.id=? ORDER BY oi.id
                """).param(id).query().listOfRows();
    }

    public List<Map<String, Object>> attempts(long id) {
        return jdbc.sql("""
                SELECT a.id, a.attempt_no AS lan_giao,
                       DATE_FORMAT(a.started_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS bat_dau,
                       DATE_FORMAT(a.ended_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ket_thuc,
                       a.result_code AS ket_qua, a.failure_reason_code AS ly_do_that_bai,
                       a.cod_collected AS cod_thu, CAST(a.proof_photos AS CHAR) AS anh,
                       a.note AS ghi_chu, u.full_name AS nhan_vien
                FROM delivery_attempts a JOIN users u ON u.id=a.delivery_staff_id
                WHERE a.shipment_id=? ORDER BY a.attempt_no DESC, a.id DESC
                """).param(id).query().listOfRows();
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

    public int assign(long id, long staffId) {
        return jdbc.sql("""
                UPDATE shipments SET delivery_staff_id = ?, assigned_at = NOW(3)
                WHERE id = ? AND status_code IN ('created', 'assigned') AND handed_over_at IS NULL""")
                .params(staffId, id).update();
    }

    /** Xác nhận kho đã bàn giao vận đơn cho người giao; không đổi người giao và không ghi đè mốc đã có. */
    public int handOver(long id, long expectedStaffId, Instant expectedAssignedAt) {
        return jdbc.sql("""
                UPDATE shipments
                SET status_code = 'handed_over', handed_over_at = NOW(3)
                WHERE id = ?
                  AND status_code = 'assigned'
                  AND delivery_staff_id = ?
                  AND assigned_at = ?
                  AND handed_over_at IS NULL""")
                .params(id, expectedStaffId, LocalDateTime.ofInstant(expectedAssignedAt, ZoneOffset.UTC)).update();
    }

    // shortcut: lịch sử hẹn dựa vào thông báo còn lưu; tách bảng sự kiện khi nhóm duyệt migration.
    public List<Map<String, Object>> schedulingHistory(long id) {
        return jdbc.sql("""
                SELECT JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.hen_lai_luc')) AS hen_lai_luc,
                       JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.ly_do')) AS ly_do,
                       JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.nguoi_hen')) AS nguoi_hen,
                       JSON_EXTRACT(n.payload, '$.lan_giao') AS lan_giao
                FROM notifications n JOIN shipments s ON s.delivery_staff_id=n.user_id
                WHERE s.id=? AND n.type_code='order_status'
                  AND JSON_UNQUOTE(JSON_EXTRACT(n.payload, '$.event'))='delivery_rescheduled'
                  AND JSON_EXTRACT(n.payload, '$.shipment_id')=s.id
                ORDER BY n.id DESC
                """).param(id).query().listOfRows();
    }

    public int reschedule(long id, long attempts, Instant appointment) {
        var time = LocalDateTime.ofInstant(appointment, ZoneOffset.UTC);
        return jdbc.sql("""
                UPDATE shipments s SET status_code='rescheduled', rescheduled_at=?
                WHERE s.id=? AND s.status_code='failed' AND ? > NOW(3)
                  AND s.delivery_staff_id IS NOT NULL AND s.assigned_at IS NOT NULL
                  AND s.handed_over_at >= s.assigned_at
                  AND (SELECT MAX(a.attempt_no) FROM delivery_attempts a WHERE a.shipment_id=s.id)=?
                  AND EXISTS (SELECT 1 FROM delivery_attempts a WHERE a.shipment_id=s.id
                              AND a.attempt_no=? AND a.result_code='failed' AND a.ended_at IS NOT NULL
                              AND a.failure_reason_code <> 'refused')
                  AND NOT EXISTS (SELECT 1 FROM delivery_attempts a WHERE a.shipment_id=s.id AND a.result_code IS NULL)
                """).params(time, id, time, attempts, attempts).update();
    }

    // shortcut: thông tin yêu cầu hoàn kho lưu qua thông báo kèm payload; tách bảng sự kiện khi nhóm duyệt migration.
    public int requestReturn(long id, long attempts) {
        return jdbc.sql("""
                UPDATE shipments s SET status_code = 'returning'
                WHERE s.id = ? AND s.status_code = 'failed'
                  AND s.delivery_staff_id IS NOT NULL AND s.assigned_at IS NOT NULL
                  AND s.handed_over_at IS NOT NULL AND s.handed_over_at >= s.assigned_at
                  AND s.returned_at IS NULL
                  AND (SELECT MAX(a.attempt_no) FROM delivery_attempts a WHERE a.shipment_id = s.id) = ?
                  AND EXISTS (SELECT 1 FROM delivery_attempts a WHERE a.shipment_id = s.id
                              AND a.attempt_no = ? AND a.result_code = 'failed' AND a.ended_at IS NOT NULL)
                  AND NOT EXISTS (SELECT 1 FROM delivery_attempts a WHERE a.shipment_id = s.id AND a.result_code IS NULL)
                """).params(id, attempts, attempts).update();
    }

    /** Kiểm giờ hẹn trong UPDATE để yêu cầu trước giờ không thể mở lần giao mới. */
    public int startDelivery(long id, long staffId, String fromStatus) {
        return jdbc.sql("""
                UPDATE shipments
                SET status_code = 'in_transit'
                WHERE id = ?
                  AND status_code = ?
                  AND (status_code = 'handed_over' OR (status_code = 'rescheduled' AND rescheduled_at <= NOW(3)))
                  AND delivery_staff_id = ?
                  AND assigned_at IS NOT NULL
                  AND handed_over_at IS NOT NULL
                  AND handed_over_at >= assigned_at""")
                .params(id, fromStatus, staffId).update();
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

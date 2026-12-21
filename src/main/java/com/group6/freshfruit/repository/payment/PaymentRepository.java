package com.group6.freshfruit.repository.payment;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Giao dịch thanh toán online (`payment_transactions`) qua cổng VNPay; `gateway_code` = `vnpay`
 * (FK lookup `payment_gateway` có `vnpay`, `momo`).
 * LUỒNG: PaymentService -> PaymentRepository -> payment_transactions (+ đọc orders, v_order_totals).
 * LƯU Ý KHI SỬA:
 * - khoaDon() và khoaGiaoDich() khóa dòng (FOR UPDATE) tới hết transaction: hai lần bấm "thanh toán" hoặc hai lần
 *   báo kết quả cùng lúc phải chờ nhau. Chỉ gọi trong transaction của service.
 * - ghiKetQua() có điều kiện trạng thái cũ (`created`/`expired`): báo lại kết quả không ghi đè lần hai.
 * - Mọi mốc giờ là UTC như các cột datetime khác (xem util/TimeUtil).
 */
@Repository
public class PaymentRepository {

    static final String CONG = "vnpay";

    /** Giao dịch kèm trạng thái đơn, đã khóa cả hai dòng. `soTien`: số tiền của giao dịch, để so với số cổng báo về. */
    public record GiaoDich(long id, long orderId, long userId, String trangThaiGd, String trangThaiDon,
            LocalDateTime hanThanhToan, BigDecimal soTien) {}

    private final JdbcClient jdbc;

    PaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Khóa đơn rồi đọc chủ, trạng thái, hạn và tổng tiền. Rỗng nếu không có đơn. */
    public Optional<Map<String, Object>> khoaDon(long orderId) {
        boolean co = jdbc.sql("SELECT id FROM orders WHERE id = ? FOR UPDATE").param(orderId).query(Long.class).optional().isPresent();
        if (!co) return Optional.empty();
        return jdbc.sql("""
                SELECT o.user_id, o.order_no AS ma_don, o.status_code AS trang_thai, o.payment_method_code AS phuong_thuc,
                       o.payment_due_at AS han, t.total AS tong_tien
                FROM orders o JOIN v_order_totals t ON t.order_id = o.id WHERE o.id = ?""")
                .param(orderId).query().listOfRows().stream().findFirst();
    }

    /** Mã giao dịch `created` còn hạn của đơn, để bấm thanh toán lại không sinh thêm link sống. */
    public Optional<String> giaoDichConHan(long orderId, LocalDateTime now) {
        return jdbc.sql("""
                SELECT gateway_txn_ref FROM payment_transactions
                WHERE order_id = ? AND gateway_code = ? AND status_code = 'created' AND expires_at > ?
                ORDER BY id DESC LIMIT 1""")
                .params(orderId, CONG, now).query(String.class).optional();
    }

    public void taoGiaoDich(long orderId, String ma, BigDecimal soTien, LocalDateTime hetHan) {
        jdbc.sql("""
                INSERT INTO payment_transactions (order_id, gateway_code, gateway_txn_ref, amount, status_code, expires_at)
                VALUES (?, ?, ?, ?, 'created', ?)""")
                .params(orderId, CONG, ma, soTien, hetHan).update();
    }

    /**
     * Khách đổi đơn sang COD: link VNPay còn mở của đơn thành `expired`. VNPay vẫn báo "đã trả" sau đó thì
     * PaymentResult gặp đơn không còn chờ trả (KHONG_HOP_LE): ghi `success` + `late_payment` như tiền về muộn, không đổi đơn.
     */
    public void dongGiaoDichMo(long orderId) {
        jdbc.sql("UPDATE payment_transactions SET status_code = 'expired' WHERE order_id = ? AND status_code = 'created'")
                .param(orderId).update();
    }

    /** Khóa giao dịch và đơn của nó (FOR UPDATE trên cả hai bảng của phép JOIN). */
    public Optional<GiaoDich> khoaGiaoDich(String ma) {
        return jdbc.sql("""
                SELECT p.id, p.order_id, o.user_id, p.status_code, o.status_code, o.payment_due_at, p.amount
                FROM payment_transactions p JOIN orders o ON o.id = p.order_id
                WHERE p.gateway_code = ? AND p.gateway_txn_ref = ? FOR UPDATE""")
                .params(CONG, ma)
                .query((rs, i) -> new GiaoDich(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5),
                        rs.getObject(6, LocalDateTime.class), rs.getBigDecimal(7)))
                .optional();
    }

    /**
     * Ghi kết quả cuối; trả 0 nếu giao dịch đã có kết quả trước đó. `payload` là chuỗi JSON.
     * `chuKy`: 1 khi VNPay báo về và chữ ký đã kiểm đúng; null với giả lập (không có chữ ký). Hoàn tiền và báo cáo
     * doanh thu chỉ tính tiền đã thu khi `signature_valid = 1`.
     */
    public int ghiKetQua(long id, String trangThai, String ngoaiLe, Integer chuKy, String payload) {
        return jdbc.sql("""
                UPDATE payment_transactions SET status_code = ?, exception_code = ?, signature_valid = ?, payload = ?
                WHERE id = ? AND status_code IN ('created', 'expired')""")
                .params(trangThai, ngoaiLe, chuKy, payload, id).update();
    }

    /** Dữ liệu cho trang kết quả và trang thanh toán VNPay; chỉ đọc. */
    public Optional<Map<String, Object>> ketQua(String ma) {
        return jdbc.sql("""
                SELECT p.gateway_txn_ref AS ma_giao_dich, p.status_code AS trang_thai_gd, p.exception_code AS ngoai_le,
                       p.amount AS so_tien, o.id AS don_hang_id, o.user_id, o.order_no AS ma_don,
                       o.status_code AS trang_thai_don, o.payment_status_code AS thanh_toan, o.payment_due_at AS han
                FROM payment_transactions p JOIN orders o ON o.id = p.order_id
                WHERE p.gateway_code = ? AND p.gateway_txn_ref = ?""")
                .params(CONG, ma).query().listOfRows().stream().findFirst();
    }
}

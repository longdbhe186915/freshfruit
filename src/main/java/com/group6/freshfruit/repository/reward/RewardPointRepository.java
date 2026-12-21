package com.group6.freshfruit.repository.reward;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Sổ điểm tích lũy `loyalty_transactions` (chỉ thêm, trigger DB chặn sửa/xóa) và số dư.
 *
 * LUỒNG: RewardPointService -> RewardPointRepository -> loyalty_transactions + view v_loyalty_balances.
 * LƯU Ý KHI SỬA:
 * - Bảng là IMMUTABLE_ROW: không UPDATE, không DELETE. Hoàn điểm = ghi thêm dòng `refund_on_cancel` dương.
 * - Chống cộng trùng bằng cách khóa dòng user trước khi kiểm "đã có dòng cùng (order_id, txn_type_code)".
 * - Số dư đọc từ view `v_loyalty_balances` nếu có; nếu view chưa có, dùng SUM trên bảng gốc.
 */
@Repository
public class RewardPointRepository {

    /** Một dòng lịch sử điểm đã dịch sang tiếng Việt cho giao diện. */
    public record DongDiem(long id, String loai, int diem, Long donHangId, String maDon, String thoiDiem) {}

    /** Khách hoạt động và số dư hiện tại cho màn Shop Owner. */
    public record KhachDiem(long id, String hoTen, String email, String soDienThoai, int soDu) {}

    private final JdbcClient jdbc;

    RewardPointRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Tổng điểm khả dụng = tổng cộng trừ tổng trừ (points có dấu, nên chỉ cần SUM). */
    public int soDu(long userId) {
        return jdbc.sql("SELECT COALESCE(SUM(points), 0) FROM loyalty_transactions WHERE user_id = ?")
                .param(userId).query(Integer.class).single();
    }

    /**
     * Điểm xét hạng = earn dương trừ điểm thu hồi do hoàn đơn (adjust âm gắn đơn), để đơn đã hoàn không giữ hạng.
     * Tiêu điểm, hoàn điểm khi hủy và điều chỉnh thủ công (không gắn đơn) không đổi hạng.
     */
    public long diemXetHang(long userId) {
        return jdbc.sql("""
                        SELECT GREATEST(COALESCE(SUM(points), 0), 0)
                        FROM loyalty_transactions
                        WHERE user_id = ?
                          AND ((txn_type_code = 'earn' AND points > 0)
                            OR (txn_type_code = 'adjust' AND points < 0 AND order_id IS NOT NULL))""")
                .param(userId).query(Long.class).single();
    }

    /** Tìm một trang khách hoạt động và số dư cho màn Shop Owner. */
    public List<KhachDiem> khachHang(String tuKhoa, int kichThuoc, int boQua) {
        return jdbc.sql("""
                        SELECT u.id, u.full_name, u.email, u.phone,
                               COALESCE((SELECT SUM(t.points) FROM loyalty_transactions t WHERE t.user_id = u.id), 0) AS so_du
                        FROM users u
                        WHERE u.status_code = 'active'
                          AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                      WHERE ur.user_id = u.id AND r.code = 'customer' AND r.is_active = 1)
                          AND (? IS NULL OR LOWER(CONCAT_WS(' ', u.full_name, u.email, u.phone))
                               LIKE CONCAT('%', LOWER(?), '%'))
                        ORDER BY u.full_name, u.id
                        LIMIT ? OFFSET ?""")
                .params(tuKhoa, tuKhoa, kichThuoc, boQua)
                .query((rs, n) -> new KhachDiem(rs.getLong("id"), rs.getString("full_name"),
                        rs.getString("email"), rs.getString("phone"), rs.getInt("so_du")))
                .list();
    }

    /** Tổng khách hoạt động phù hợp từ khóa, dùng để tính số trang. */
    public long demKhachHang(String tuKhoa) {
        return jdbc.sql("""
                        SELECT COUNT(*)
                        FROM users u
                        WHERE u.status_code = 'active'
                          AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                      WHERE ur.user_id = u.id AND r.code = 'customer' AND r.is_active = 1)
                          AND (? IS NULL OR LOWER(CONCAT_WS(' ', u.full_name, u.email, u.phone))
                               LIKE CONCAT('%', LOWER(?), '%'))""")
                .params(tuKhoa, tuKhoa)
                .query(Long.class).single();
    }

    /** Khóa khách đang hoạt động để cộng/trừ và kiểm tra số dư trong một transaction. */
    public boolean khoaKhachHoatDong(long userId) {
        return jdbc.sql("""
                        SELECT u.id FROM users u
                        WHERE u.id = ? AND u.status_code = 'active'
                          AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                      WHERE ur.user_id = u.id AND r.code = 'customer' AND r.is_active = 1)
                        FOR UPDATE""")
                .param(userId).query(Long.class).optional().isPresent();
    }

    /** Khóa hàng tài khoản để việc trừ điểm khi đặt đơn không chạy đua với điều chỉnh thủ công. */
    public void khoaNguoiDungChoGhi(long userId) {
        jdbc.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(userId).query(Long.class).optional();
    }

    /**
     * Đã có dòng cùng loại cho đơn này chưa. Dùng để tích điểm idempotent:
     * gọi confirmReceived hai lần vẫn chỉ cộng một lần.
     */
    public boolean daCoChoDon(long orderId, String loai) {
        return jdbc.sql("SELECT COUNT(*) FROM loyalty_transactions WHERE order_id = ? AND txn_type_code = ?")
                .params(orderId, loai).query(Long.class).single() > 0;
    }

    /** Tổng điểm đã dùng của đơn (số âm trong sổ) — dùng để biết cần hoàn bao nhiêu. */
    public int diemDaTruCuaDon(long orderId) {
        return jdbc.sql("""
                        SELECT COALESCE(-SUM(points), 0) FROM loyalty_transactions
                        WHERE order_id = ? AND txn_type_code = 'redeem'""")
                .param(orderId).query(Integer.class).single();
    }

    /** Tổng điểm earn dương của một đơn, dùng để thu hồi khi hoàn hàng/hoàn tiền hoàn tất. */
    public int diemEarnCuaDon(long orderId) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(points), 0) FROM loyalty_transactions
                        WHERE order_id = ? AND txn_type_code = 'earn' AND points > 0""")
                .param(orderId).query(Integer.class).single();
    }

    /** Ghi một dòng sổ điểm. `points` có dấu: cộng dương, trừ âm. */
    public void ghi(long userId, Long orderId, String loai, int points) {
        jdbc.sql("INSERT INTO loyalty_transactions (user_id, order_id, txn_type_code, points) VALUES (?, ?, ?, ?)")
                .params(userId, orderId, loai, points).update();
    }

    /** Lịch sử điểm mới nhất trước, kèm mã đơn để khách đối chiếu. */
    public List<Map<String, Object>> lichSu(long userId) {
        return jdbc.sql("""
                        SELECT t.id, t.txn_type_code AS loai, t.points AS diem, t.order_id,
                               o.order_no AS ma_don, DATE_FORMAT(t.created_at, '%Y-%m-%d %H:%i') AS thoi_diem
                        FROM loyalty_transactions t LEFT JOIN orders o ON o.id = t.order_id
                        WHERE t.user_id = ? ORDER BY t.id DESC""")
                .param(userId).query().listOfRows();
    }

    /** Tổng điểm earn trọn đời và tổng đã dùng (trị tuyệt đối), cho thẻ số dư. */
    public Map<String, Object> tongHop(long userId) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(CASE WHEN txn_type_code = 'earn' AND points > 0
                                                 THEN points ELSE 0 END), 0) AS da_tich,
                               COALESCE(-SUM(CASE WHEN txn_type_code = 'redeem' AND points < 0
                                                  THEN points ELSE 0 END), 0) AS da_dung
                        FROM loyalty_transactions WHERE user_id = ?""")
                .param(userId).query().listOfRows().stream().findFirst()
                .orElse(Map.of("da_tich", 0, "da_dung", 0));
    }
}

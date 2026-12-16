package com.group6.freshfruit.repository;

import com.group6.freshfruit.util.TextSearch;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Voucher của shop (bảng `vouchers`), kho voucher của khách (`customer_vouchers`) và lượt dùng.
 *
 * LUỒNG: VoucherService -> VoucherRepository -> vouchers, customer_vouchers, orders (đếm lượt dùng).
 * LƯU Ý KHI SỬA:
 * - "Đã dùng" đếm từ `orders.voucher_id`, KHÔNG lưu cột riêng: đơn đã ghi voucher thì không sửa được,
 *   nên đếm là nguồn đúng duy nhất. "Còn lại" = total_quantity − đã dùng.
 * - Voucher riêng là voucher chỉ có một người trong `customer_vouchers`; luôn có `total_quantity = 1`.
 * - Không đọc `v_voucher_usage` vì tên cột của view chưa chốt; đếm trực tiếp từ bảng gốc cho chắc.
 * - Số lượt mỗi khách cũng đếm từ orders.voucher_id; checkout khóa dòng vouchers trong lúc đặt đơn để không vượt trần đồng thời.
 * - Giới hạn mỗi voucher được lưu trong app_settings với key voucher_max_uses_per_customer_{id}.
 */
@Repository
public class VoucherRepository {

    /** Một voucher nhìn từ phía khách: đã lưu hay chưa, còn lượt hay không. */
    public record VoucherKhach(long id, String ma, String ten, String loaiGiam, BigDecimal giaTriGiam,
            BigDecimal tranGiam, BigDecimal donToiThieu, LocalDateTime batDau, LocalDateTime ketThuc,
            int tongSoLuong, int daDung, boolean daLuu, boolean rieng) {}

    /** Một dòng màn quản lý voucher của shop, kèm số liệu thống kê nhanh. */
    public record VoucherShop(long id, String ma, String ten, String loaiGiam, BigDecimal giaTriGiam,
            BigDecimal tranGiam, BigDecimal donToiThieu, int tongSoLuong, int daDung, int daLuu,
            Long nguoiNhanId, String nguoiNhan, LocalDateTime batDau, LocalDateTime ketThuc, String trangThai) {}

    /** Voucher đã kiểm đủ điều kiện áp vào một đơn cụ thể. */
    public record VoucherApDung(long id, String ma, String loaiGiam, BigDecimal giaTriGiam, BigDecimal tranGiam,
            BigDecimal donToiThieu, Long nguoiNhanId, int tongSoLuong, int daDung,
            int soLanToiDaMoiKhach, int daDungCuaKhach) {

        public boolean conLuot() {
            return daDung < tongSoLuong;
        }
    }

    private static final String GIOI_HAN_MOI_KHACH = "voucher_max_uses_per_customer_";

    private static final String COT = """

            v.id, v.code, v.name, v.discount_type_code, v.discount_value, v.max_discount, v.min_order_value,
            v.total_quantity,
            (SELECT MIN(cv.user_id) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) AS nguoi_nhan_id,
            v.starts_at, v.ends_at, v.status_code,
            (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id) AS da_dung,
            (SELECT COUNT(*) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) AS da_luu
            """;

    private final JdbcClient jdbc;

    VoucherRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- Phía khách ----------

    /**
     * Voucher công khai đang trong thời gian phát (chưa tính trần số lượng, service tự lọc).
     * `userId` null = khách chưa đăng nhập, khi đó `da_luu` luôn false (dùng toán tử NULL-safe `<=>`).
     */
    public List<Map<String, Object>> congKhai(Long userId) {
        return jdbc.sql("""
                        SELECT v.id, v.code, v.name, v.discount_type_code, v.discount_value, v.max_discount,
                               v.min_order_value, v.starts_at, v.ends_at, v.total_quantity,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id) AS da_dung,
                               EXISTS (SELECT 1 FROM customer_vouchers cv WHERE cv.voucher_id = v.id
                                       AND cv.user_id <=> ?) AS da_luu
                        FROM vouchers v
                        WHERE (v.total_quantity > 1
                               OR NOT EXISTS (SELECT 1 FROM customer_vouchers cv WHERE cv.voucher_id = v.id)
                               OR (SELECT COUNT(*) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) > 1)
                          AND v.status_code = 'active'
                          AND v.starts_at <= UTC_TIMESTAMP(3) AND v.ends_at > UTC_TIMESTAMP(3)
                        ORDER BY v.ends_at, v.id DESC""")
                .param(1, userId, java.sql.Types.BIGINT).query().listOfRows();
    }

    /** Inventory voucher cá nhân: voucher đã lưu và voucher riêng được cấp cho chính khách. */
    public List<Map<String, Object>> khoCuaKhach(long userId) {
        return jdbc.sql("""
                        SELECT v.id, v.code, v.name, v.discount_type_code, v.discount_value, v.max_discount,
                               v.min_order_value, v.starts_at, v.ends_at, v.total_quantity, v.status_code,
                               (SELECT COUNT(*) FROM customer_vouchers cvdem WHERE cvdem.voucher_id = v.id) = 1 AS voucher_rieng,
                               (cv.user_id IS NOT NULL) AS da_luu,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND o.user_id = ?) AS da_dung_cua_toi,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id) AS da_dung,
                               COALESCE((SELECT CAST(s.value_text AS UNSIGNED) FROM app_settings s
                                         WHERE s.shop_id = v.shop_id
                                           AND s.setting_key = CONCAT(?, v.id)), 1) AS so_lan_toi_da_moi_khach
                        FROM vouchers v
                        LEFT JOIN customer_vouchers cv ON cv.voucher_id = v.id AND cv.user_id = ?
                        WHERE cv.user_id IS NOT NULL OR EXISTS (SELECT 1 FROM customer_vouchers cvrieng WHERE cvrieng.voucher_id = v.id AND cvrieng.user_id = ?)
                        ORDER BY v.ends_at, v.id DESC""")
                .params(userId, GIOI_HAN_MOI_KHACH, userId, userId).query().listOfRows();
    }

    public Optional<Long> findIdByCode(long shopId, String code) {
        return jdbc.sql("SELECT id FROM vouchers WHERE shop_id = ? AND code = ?")
                .params(shopId, code).query(Long.class).optional();
    }

    /** Lưu voucher vào kho; lưu hai lần không tạo thêm dòng. */
    public int luu(long userId, long voucherId) {
        return jdbc.sql("""
                        INSERT INTO customer_vouchers (user_id, voucher_id, saved_at)
                        SELECT ?, ?, UTC_TIMESTAMP(3) FROM DUAL
                        WHERE NOT EXISTS (SELECT 1 FROM customer_vouchers WHERE user_id = ? AND voucher_id = ?)""")
                .params(userId, voucherId, userId, voucherId).update();
    }

    /** Voucher còn hiệu lực để đưa vào ô chọn ở trang thanh toán (đã lưu, hoặc voucher riêng của tôi). */
    public Optional<VoucherApDung> apDungDuoc(long voucherId, long userId) {
        return jdbc.sql("""
                        SELECT v.id, v.code, v.discount_type_code, v.discount_value, v.max_discount, v.min_order_value,
                               (CASE WHEN (SELECT COUNT(*) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) = 1
                                     THEN (SELECT MIN(cv.user_id) FROM customer_vouchers cv WHERE cv.voucher_id = v.id)
                                     ELSE NULL END) AS nguoi_nhan_id,
                               v.total_quantity,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id) AS da_dung,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND o.user_id = ?) AS da_dung_cua_khach,
                               COALESCE((SELECT CAST(s.value_text AS UNSIGNED) FROM app_settings s
                                         WHERE s.shop_id = v.shop_id
                                           AND s.setting_key = CONCAT(?, v.id)), 1) AS so_lan_toi_da_moi_khach
                        FROM vouchers v
                        WHERE v.id = ? AND v.status_code = 'active'
                          AND v.starts_at <= UTC_TIMESTAMP(3) AND v.ends_at > UTC_TIMESTAMP(3)
                          AND (v.total_quantity > 1
                               OR NOT EXISTS (SELECT 1 FROM customer_vouchers cv WHERE cv.voucher_id = v.id)
                               OR EXISTS (SELECT 1 FROM customer_vouchers cv WHERE cv.voucher_id = v.id AND cv.user_id = ?)
                               OR (SELECT COUNT(*) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) > 1)""")
                .params(userId, GIOI_HAN_MOI_KHACH, voucherId, userId)
                .query((rs, n) -> new VoucherApDung(rs.getLong("id"), rs.getString("code"),
                        rs.getString("discount_type_code"), rs.getBigDecimal("discount_value"),
                        rs.getBigDecimal("max_discount"), rs.getBigDecimal("min_order_value"),
                        rs.getObject("nguoi_nhan_id", Long.class), rs.getInt("total_quantity"), rs.getInt("da_dung"),
                        rs.getInt("so_lan_toi_da_moi_khach"), rs.getInt("da_dung_cua_khach")))
                .optional();
    }

    /** Khóa voucher trong lúc đặt đơn để hai lần dùng đồng thời không vượt giới hạn mỗi khách. */
    public void lockForUse(long voucherId) {
        jdbc.sql("SELECT id FROM vouchers WHERE id = ? FOR UPDATE").param(voucherId).query(Long.class).optional();
    }

    /** Lưu giới hạn theo voucher trong kho cấu hình hiện có; voucher cũ chưa cấu hình mặc định là 1. */
    public void setMaxUsesPerCustomer(long shopId, long voucherId, int limit) {
        String key = GIOI_HAN_MOI_KHACH + voucherId;
        jdbc.sql("""
                        INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                        VALUES (?, ?, ?, 'int', ?)""")
                .params(shopId, key, limit, "Số lần tối đa mỗi khách sử dụng voucher " + voucherId).update();
    }

    /** Mã của một voucher; dùng để ghi snapshot mã vào đơn nếu cần hiển thị. */
    public Optional<String> code(long voucherId) {
        return jdbc.sql("SELECT code FROM vouchers WHERE id = ?").param(voucherId).query(String.class).optional();
    }

    // ---------- Phía shop ----------

    /** Danh sách voucher của shop, lọc theo trạng thái lưu trong DB và từ khóa mã/tên. */
    public List<VoucherShop> cuaShop(long shopId, String trangThai, String tuKhoa) {
        return jdbc.sql("""
                        SELECT """ + COT + """
                               , u.full_name AS nguoi_nhan
                        FROM vouchers v
                        LEFT JOIN users u ON u.id = (SELECT MIN(cv.user_id) FROM customer_vouchers cv WHERE cv.voucher_id = v.id)
                        WHERE v.shop_id = ?
                          AND (? IS NULL OR v.status_code = ?)
                        ORDER BY v.starts_at DESC, v.id DESC""")
                .params(shopId, trangThai, trangThai)
                .query((rs, n) -> new VoucherShop(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("discount_type_code"), rs.getBigDecimal("discount_value"),
                        rs.getBigDecimal("max_discount"), rs.getBigDecimal("min_order_value"),
                        rs.getInt("total_quantity"), rs.getInt("da_dung"), rs.getInt("da_luu"),
                        rs.getObject("nguoi_nhan_id", Long.class), rs.getString("nguoi_nhan"),
                        rs.getTimestamp("starts_at").toLocalDateTime(), rs.getTimestamp("ends_at").toLocalDateTime(),
                        rs.getString("status_code")))
                .list().stream()
                .filter(v -> TextSearch.khopMotTrong(tuKhoa, v.ma(), v.ten()))
                .toList();
    }

    public Optional<VoucherShop> motCuaShop(long shopId, long id) {
        return jdbc.sql("""
                        SELECT """ + COT + """
                               , u.full_name AS nguoi_nhan
                        FROM vouchers v
                        LEFT JOIN users u ON u.id = (SELECT MIN(cv.user_id) FROM customer_vouchers cv WHERE cv.voucher_id = v.id)
                        WHERE v.shop_id = ? AND v.id = ?""")
                .params(shopId, id)
                .query((rs, n) -> new VoucherShop(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("discount_type_code"), rs.getBigDecimal("discount_value"),
                        rs.getBigDecimal("max_discount"), rs.getBigDecimal("min_order_value"),
                        rs.getInt("total_quantity"), rs.getInt("da_dung"), rs.getInt("da_luu"),
                        rs.getObject("nguoi_nhan_id", Long.class), rs.getString("nguoi_nhan"),
                        rs.getTimestamp("starts_at").toLocalDateTime(), rs.getTimestamp("ends_at").toLocalDateTime(),
                        rs.getString("status_code")))
                .optional();
    }

    public long insert(long shopId, String code, String name, String loaiGiam, BigDecimal giaTri,
            BigDecimal tranGiam, BigDecimal donToiThieu, int soLuong, Long nguoiNhanId,
            LocalDateTime batDau, LocalDateTime ketThuc, String trangThai) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO vouchers (shop_id, code, name, discount_type_code, discount_value, max_discount,
                                              min_order_value, total_quantity, starts_at, ends_at, status_code)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(shopId, code, name, loaiGiam, giaTri, tranGiam, donToiThieu, soLuong,
                        batDau, ketThuc, trangThai)
                .update(keys);
        if (nguoiNhanId != null) luu(nguoiNhanId, keys.getKey().longValue());
        return keys.getKey().longValue();
    }

    /**
     * Sửa thông tin voucher. WHERE có điều kiện trạng thái để không sửa được voucher đã `ended`;
     * service kiểm thêm cửa sổ thời gian trước khi gọi. Trả 0 nếu voucher không còn trạng thái cho phép.
     */
    public int update(long shopId, long id, String name, Integer soLuong, BigDecimal donToiThieu,
            BigDecimal tranGiam, LocalDateTime ketThuc) {
        return jdbc.sql("""
                        UPDATE vouchers SET name = ?, total_quantity = COALESCE(?, total_quantity),
                               min_order_value = COALESCE(?, min_order_value), max_discount = ?,
                               ends_at = COALESCE(?, ends_at)
                        WHERE shop_id = ? AND id = ? AND status_code IN ('scheduled', 'active', 'paused')""")
                .params(name, soLuong, donToiThieu, tranGiam, ketThuc, shopId, id).update();
    }

    /** Đổi trạng thái có kiểm trạng thái nguồn; trả 0 khi người khác vừa đổi. */
    public int doiTrangThai(long shopId, long id, String tu, String den) {
        return jdbc.sql("UPDATE vouchers SET status_code = ? WHERE shop_id = ? AND id = ? AND status_code = ?")
                .params(den, shopId, id, tu).update();
    }

    /** Người nhận voucher bồi thường còn tồn tại và đang hoạt động. */
    public Optional<String> nguoiNhanHoatDong(long userId) {
        return jdbc.sql("SELECT full_name FROM users WHERE id = ? AND status_code = 'active'")
                .param(userId).query(String.class).optional();
    }

    /** Khách đang hoạt động, để chọn người nhận voucher bồi thường. Lọc theo tên/email/SĐT. */
    public List<Map<String, Object>> khachHoatDong(String tuKhoa) {
        return jdbc.sql("""
                        SELECT u.id, u.full_name, u.email, u.phone
                        FROM users u
                        WHERE u.status_code = 'active'
                          AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                      WHERE ur.user_id = u.id AND r.code = 'customer')
                        ORDER BY u.full_name""")
                .query().listOfRows().stream()
                .filter(r -> TextSearch.khopMotTrong(tuKhoa,
                        String.valueOf(r.get("full_name")),
                        String.valueOf(r.get("email")),
                        String.valueOf(r.get("phone"))))
                .limit(30)
                .toList();
    }

    /** Số liệu hiệu quả của một voucher. Tên trường snake_case vì trả thẳng ra JSON cho màn chủ shop. */
    public record ThongKeVoucher(long id, String ma, int tong_so_luong, int da_luu, int da_dung, int con_lai,
            BigDecimal tong_giam) {}

    /**
     * Thống kê từ bảng gốc: `da_luu` từ `customer_vouchers`, `da_dung` và `tong_giam` từ `orders`.
     * Không đọc view thống kê để không phụ thuộc tên cột chưa chốt.
     */
    public Optional<ThongKeVoucher> thongKe(long shopId, long id) {
        return jdbc.sql("""
                        SELECT v.id, v.code, v.total_quantity,
                               (SELECT COUNT(*) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) AS da_luu,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id) AS da_dung,
                               COALESCE((SELECT SUM(o.voucher_discount) FROM orders o WHERE o.voucher_id = v.id), 0)
                                   AS tong_giam
                        FROM vouchers v WHERE v.shop_id = ? AND v.id = ?""")
                .params(shopId, id)
                .query((rs, n) -> new ThongKeVoucher(rs.getLong("id"), rs.getString("code"),
                        rs.getInt("total_quantity"), rs.getInt("da_luu"), rs.getInt("da_dung"),
                        Math.max(0, rs.getInt("total_quantity") - rs.getInt("da_dung")),
                        rs.getBigDecimal("tong_giam")))
                .optional();
    }

    /** Đã cấp voucher cùng mã cho đúng người này chưa; dùng để chặn cấp bồi thường trùng. */
    public boolean daCapCho(long shopId, String code, long userId) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM vouchers v JOIN customer_vouchers cv ON cv.voucher_id = v.id
                        WHERE v.shop_id = ? AND v.code = ? AND cv.user_id = ?""")
                .params(shopId, code, userId).query(Long.class).single() > 0;
    }

    /** Dời ngày bắt đầu về hiện tại khi chủ shop kích hoạt sớm voucher đang `scheduled`. */
    public int batDauSom(long shopId, long id) {
        return jdbc.sql("""
                        UPDATE vouchers SET starts_at = UTC_TIMESTAMP(3)
                        WHERE shop_id = ? AND id = ? AND status_code = 'scheduled'""")
                .params(shopId, id).update();
    }
}

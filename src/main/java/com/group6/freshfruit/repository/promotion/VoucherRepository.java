package com.group6.freshfruit.repository.promotion;

import com.group6.freshfruit.util.TextSearch;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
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
 * - Mọi chỗ đếm "đã dùng" và cộng tiền giảm chỉ tính đơn có cờ `counts_voucher_usage` của trạng thái đơn
 *   (cùng luật với view `v_voucher_usage`): đơn hủy, bị từ chối, giao thất bại trả lại lượt cho khách.
 * - Phía khách nhận cả `scheduled` khi đã tới `starts_at`: không có job đổi `scheduled` → `active`.
 * - Voucher riêng là voucher có `recipient_user_id` (DB bắt `total_quantity = 1`); dùng hằng NGUOI_NHAN, không đoán theo
 *   số người trong `customer_vouchers` vì voucher công khai ai cũng lưu được.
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
            Long nguoiNhanId, String nguoiNhan, LocalDateTime batDau, LocalDateTime ketThuc, String trangThai,
            List<String> hangDuocDung, boolean voucherBoiThuong, int soLanToiDaMoiKhach, String lyDoBoiThuong) {}

    /** Voucher đã kiểm đủ điều kiện áp vào một đơn cụ thể. */
    public record VoucherApDung(long id, String ma, String loaiGiam, BigDecimal giaTriGiam, BigDecimal tranGiam,
            BigDecimal donToiThieu, Long nguoiNhanId, int tongSoLuong, int daDung,
            int soLanToiDaMoiKhach, int daDungCuaKhach, List<String> hangDuocDung, boolean voucherBoiThuong) {

        public boolean conLuot() {
            return daDung < tongSoLuong;
        }
    }

    private static final String GIOI_HAN_MOI_KHACH = "voucher_max_uses_per_customer_";
    private static final String HANG_DUOC_DUNG = "voucher_allowed_tiers_";
    private static final String BOI_THUONG = "voucher_compensation_";
    /**
     * Đơn `o` được tính là đã dùng voucher, cùng luật với view v_voucher_usage. Mọi chỗ đếm lượt phải dùng hằng này.
     * Có khoảng trắng hai đầu vì text block tự xóa khoảng trắng cuối dòng ("AND " thành "AND").
     */
    private static final String TINH_LUOT = " fn_meta_flag(o.status_lk, o.status_code, 'counts_voucher_usage') = 1 ";
    /**
     * Trạng thái khách thấy, tính theo giờ vì không có job đổi `status_code` (cùng thứ tự với ShopVoucherDto.tu):
     * voucher đặt lịch đã tới giờ là `active`, voucher quá hạn là `ended`.
     */
    private static final String TRANG_THAI_HIEN = """
            CASE WHEN v.status_code = 'ended' OR v.ends_at <= UTC_TIMESTAMP(3) THEN 'ended'
                 WHEN v.starts_at > UTC_TIMESTAMP(3) THEN 'scheduled'
                 WHEN v.status_code = 'paused' THEN 'paused'
                 ELSE 'active' END AS status_code,
            """;
    private static final String LY_DO_BOI_THUONG = "voucher_compensation_reason_";
    /** Số lần tối đa mỗi khách được dùng; voucher cũ chưa cấu hình là 1. */
    private static final String SO_LAN_MOI_KHACH = "COALESCE((SELECT CAST(s.value_text AS UNSIGNED) FROM app_settings s"
            + " WHERE s.shop_id = v.shop_id AND s.setting_key = CONCAT('" + GIOI_HAN_MOI_KHACH + "', v.id)), 1)";
    /** Khách (tham số `?`, NULL = chưa đăng nhập) chưa dùng hết số lần cho phép mỗi khách. */
    private static final String CON_LUOT_CUA_TOI =
            "((SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND" + TINH_LUOT + "AND o.user_id <=> ?)"
            + " < " + SO_LAN_MOI_KHACH + ") AS con_luot_cua_toi,\n";
    private static final String LA_BOI_THUONG = "(EXISTS (SELECT 1 FROM app_settings s WHERE s.shop_id = v.shop_id"
            + " AND s.setting_key = CONCAT('" + BOI_THUONG + "', v.id) AND s.value_text = 'true')"
            + " OR EXISTS (SELECT 1 FROM complaints c WHERE c.compensation_voucher_id = v.id))";
    /**
     * Người nhận voucher riêng: cột `recipient_user_id` (NULL = công khai, ghi khi tạo). Voucher bồi thường cấp trước khi
     * ghi cột này lấy người nhận từ `customer_vouchers`. Không đoán theo số người đã lưu: voucher công khai ai cũng lưu được.
     */
    private static final String NGUOI_NHAN = "COALESCE(v.recipient_user_id, CASE WHEN " + LA_BOI_THUONG
            + " THEN (SELECT MIN(cv.user_id) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) END)";
    public static final List<String> HANG_THANH_VIEN = List.of("member", "silver", "gold", "diamond");

    /** Cột của màn quản lý voucher phía shop (cuaShop, motCuaShop). */
    private static final String COT = "\n"
            + "v.id, v.code, v.name, v.discount_type_code, v.discount_value, v.max_discount, v.min_order_value,\n"
            + "v.total_quantity, v.starts_at, v.ends_at, v.status_code,\n"
            + NGUOI_NHAN + " AS nguoi_nhan_id,\n"
            + SO_LAN_MOI_KHACH + " AS so_lan_toi_da_moi_khach,\n"
            + "(SELECT s.value_text FROM app_settings s WHERE s.shop_id = v.shop_id"
            + " AND s.setting_key = CONCAT('" + LY_DO_BOI_THUONG + "', v.id)) AS ly_do_boi_thuong,\n"
            + "(SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND" + TINH_LUOT + ") AS da_dung,\n"
            + "(SELECT COUNT(*) FROM customer_vouchers cv WHERE cv.voucher_id = v.id) AS da_luu,\n"
            + "COALESCE((SELECT s.value_text FROM app_settings s WHERE s.shop_id = v.shop_id"
            + " AND s.setting_key = CONCAT('" + HANG_DUOC_DUNG + "', v.id)), '') AS hang_duoc_dung_raw,\n"
            + LA_BOI_THUONG + " AS voucher_boi_thuong\n";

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
                        """ + TRANG_THAI_HIEN + CON_LUOT_CUA_TOI + """
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                              ) AS da_dung,
                               EXISTS (SELECT 1 FROM customer_vouchers cv WHERE cv.voucher_id = v.id
                                       AND cv.user_id <=> ?) AS da_luu,
                               COALESCE((SELECT s.value_text FROM app_settings s
                                         WHERE s.shop_id = v.shop_id AND s.setting_key = CONCAT(?, v.id)), '')
                                   AS hang_duoc_dung_raw,
                               (EXISTS (SELECT 1 FROM app_settings s
                                        WHERE s.shop_id = v.shop_id
                                          AND s.setting_key = CONCAT(?, v.id) AND s.value_text = 'true')
                                OR EXISTS (SELECT 1 FROM complaints c WHERE c.compensation_voucher_id = v.id))
                                   AS voucher_boi_thuong
                        FROM vouchers v
                        WHERE v.recipient_user_id IS NULL
                          AND v.status_code IN ('active', 'scheduled')
                          AND v.starts_at <= UTC_TIMESTAMP(3) AND v.ends_at > UTC_TIMESTAMP(3)
                        ORDER BY v.ends_at, v.id DESC""")
                .param(1, userId, java.sql.Types.BIGINT)
                .param(2, userId, java.sql.Types.BIGINT)
                .param(3, HANG_DUOC_DUNG)
                .param(4, BOI_THUONG)
                .query().listOfRows().stream().map(VoucherRepository::withTierPolicy).toList();
    }

    /** Inventory voucher cá nhân: voucher đã lưu và voucher riêng được cấp cho chính khách. */
    public List<Map<String, Object>> khoCuaKhach(long userId) {
        return jdbc.sql("""
                        SELECT v.id, v.code, v.name, v.discount_type_code, v.discount_value, v.max_discount,
                               v.min_order_value, v.starts_at, v.ends_at, v.total_quantity,
                        """ + TRANG_THAI_HIEN + CON_LUOT_CUA_TOI + "(" + NGUOI_NHAN + " IS NOT NULL) AS voucher_rieng," + """

                               (cv.user_id IS NOT NULL) AS da_luu,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                               AND o.user_id = ?) AS da_dung_cua_toi,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                              ) AS da_dung,
                               COALESCE((SELECT s.value_text FROM app_settings s
                                         WHERE s.shop_id = v.shop_id AND s.setting_key = CONCAT(?, v.id)), '')
                                   AS hang_duoc_dung_raw,
                               (EXISTS (SELECT 1 FROM app_settings s
                                        WHERE s.shop_id = v.shop_id
                                          AND s.setting_key = CONCAT(?, v.id) AND s.value_text = 'true')
                                OR EXISTS (SELECT 1 FROM complaints c WHERE c.compensation_voucher_id = v.id))
                                   AS voucher_boi_thuong
                        FROM vouchers v
                        LEFT JOIN customer_vouchers cv ON cv.voucher_id = v.id AND cv.user_id = ?
                        WHERE cv.user_id IS NOT NULL OR v.recipient_user_id = ?
                        ORDER BY v.ends_at, v.id DESC""")
                .params(userId, userId, HANG_DUOC_DUNG, BOI_THUONG, userId, userId)
                .query().listOfRows().stream().map(VoucherRepository::withTierPolicy).toList();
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
                        """ + NGUOI_NHAN + " AS nguoi_nhan_id," + """
                               v.total_quantity,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                              ) AS da_dung,
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                               AND o.user_id = ?) AS da_dung_cua_khach,
                               COALESCE((SELECT CAST(s.value_text AS UNSIGNED) FROM app_settings s
                                         WHERE s.shop_id = v.shop_id
                                           AND s.setting_key = CONCAT(?, v.id)), 1) AS so_lan_toi_da_moi_khach,
                               COALESCE((SELECT s.value_text FROM app_settings s
                                         WHERE s.shop_id = v.shop_id AND s.setting_key = CONCAT(?, v.id)), '')
                                   AS hang_duoc_dung_raw,
                               (EXISTS (SELECT 1 FROM app_settings s
                                        WHERE s.shop_id = v.shop_id
                                          AND s.setting_key = CONCAT(?, v.id) AND s.value_text = 'true')
                                OR EXISTS (SELECT 1 FROM complaints c WHERE c.compensation_voucher_id = v.id))
                                   AS voucher_boi_thuong
                        FROM vouchers v
                        WHERE v.id = ? AND v.status_code IN ('active', 'scheduled')
                          AND v.starts_at <= UTC_TIMESTAMP(3) AND v.ends_at > UTC_TIMESTAMP(3)
                          AND (""" + NGUOI_NHAN + " IS NULL OR " + NGUOI_NHAN + " = ?)")
                .params(userId, GIOI_HAN_MOI_KHACH, HANG_DUOC_DUNG, BOI_THUONG, voucherId, userId)
                .query((rs, n) -> new VoucherApDung(rs.getLong("id"), rs.getString("code"),
                        rs.getString("discount_type_code"), rs.getBigDecimal("discount_value"),
                        rs.getBigDecimal("max_discount"), rs.getBigDecimal("min_order_value"),
                        rs.getObject("nguoi_nhan_id", Long.class), rs.getInt("total_quantity"), rs.getInt("da_dung"),
                        rs.getInt("so_lan_toi_da_moi_khach"), rs.getInt("da_dung_cua_khach"),
                        docHang(rs.getString("hang_duoc_dung_raw")), rs.getBoolean("voucher_boi_thuong")))
                .optional();
    }

    /** Khóa voucher trong lúc đặt đơn để hai lần dùng đồng thời không vượt giới hạn mỗi khách. */
    public void lockForUse(long voucherId) {
        jdbc.sql("SELECT id FROM vouchers WHERE id = ? FOR UPDATE").param(voucherId).query(Long.class).optional();
    }

    /** Lưu hoặc sửa giới hạn theo voucher trong kho cấu hình hiện có; voucher cũ chưa cấu hình mặc định là 1. */
    public void setMaxUsesPerCustomer(long shopId, long voucherId, int limit) {
        String key = GIOI_HAN_MOI_KHACH + voucherId;
        jdbc.sql("""
                        INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                        VALUES (?, ?, ?, 'int', ?) AS new_value
                        ON DUPLICATE KEY UPDATE value_text = new_value.value_text""")
                .params(shopId, key, limit, "Số lần tối đa mỗi khách sử dụng voucher " + voucherId).update();
    }

    /** Lý do cấp voucher bồi thường, để chủ shop tra lại vì sao khách có voucher này. */
    public void setCompensationReason(long shopId, long voucherId, String reason) {
        jdbc.sql("""
                        INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                        VALUES (?, ?, ?, 'text', ?) AS new_value
                        ON DUPLICATE KEY UPDATE value_text = new_value.value_text""")
                .params(shopId, LY_DO_BOI_THUONG + voucherId, reason, "Lý do cấp voucher bồi thường " + voucherId)
                .update();
    }

    /** Danh sách rỗng nghĩa là mọi hạng, nên xóa khóa để voucher cũ cũng giữ cùng mặc định. */
    public void setAllowedTiers(long shopId, long voucherId, List<String> tiers) {
        String key = HANG_DUOC_DUNG + voucherId;
        if (tiers.isEmpty() || tiers.size() == HANG_THANH_VIEN.size()) {
            jdbc.sql("DELETE FROM app_settings WHERE shop_id = ? AND setting_key = ?")
                    .params(shopId, key).update();
            return;
        }
        String value = String.join(",", tiers);
        jdbc.sql("""
                        INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                        VALUES (?, ?, ?, 'text', ?) AS new_value
                        ON DUPLICATE KEY UPDATE value_text = new_value.value_text""")
                .params(shopId, key, value, "Các hạng được dùng voucher " + voucherId).update();
    }

    /** Đánh dấu voucher bồi thường để bỏ qua điều kiện hạng nhưng vẫn kiểm tra người nhận. */
    public void markCompensation(long shopId, long voucherId) {
        String key = BOI_THUONG + voucherId;
        jdbc.sql("""
                        INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                        VALUES (?, ?, 'true', 'bool', ?) AS new_value
                        ON DUPLICATE KEY UPDATE value_text = new_value.value_text""")
                .params(shopId, key, "Voucher bồi thường " + voucherId).update();
    }

    /** Mã của một voucher; dùng để ghi snapshot mã vào đơn nếu cần hiển thị. */
    public Optional<String> code(long voucherId) {
        return jdbc.sql("SELECT code FROM vouchers WHERE id = ?").param(voucherId).query(String.class).optional();
    }

    // ---------- Phía shop ----------

    /** Danh sách voucher của shop, lọc theo trạng thái lưu trong DB và từ khóa mã/tên. */
    public List<VoucherShop> cuaShop(long shopId, String trangThai, String tuKhoa) {
        return jdbc.sql(VOUCHER_SHOP + """
                        WHERE v.shop_id = ?
                          AND (? IS NULL OR v.status_code = ?)
                        ORDER BY v.starts_at DESC, v.id DESC""")
                .params(shopId, trangThai, trangThai)
                .query(VoucherRepository::docVoucherShop)
                .list().stream()
                .filter(v -> TextSearch.khopMotTrong(tuKhoa, v.ma(), v.ten()))
                .toList();
    }

    public Optional<VoucherShop> motCuaShop(long shopId, long id) {
        return jdbc.sql(VOUCHER_SHOP + "WHERE v.shop_id = ? AND v.id = ?")
                .params(shopId, id)
                .query(VoucherRepository::docVoucherShop)
                .optional();
    }

    private static final String VOUCHER_SHOP = "SELECT " + COT + ", u.full_name AS nguoi_nhan\n"
            + "FROM vouchers v LEFT JOIN users u ON u.id = " + NGUOI_NHAN + "\n";

    private static VoucherShop docVoucherShop(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new VoucherShop(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("discount_type_code"), rs.getBigDecimal("discount_value"),
                rs.getBigDecimal("max_discount"), rs.getBigDecimal("min_order_value"),
                rs.getInt("total_quantity"), rs.getInt("da_dung"), rs.getInt("da_luu"),
                rs.getObject("nguoi_nhan_id", Long.class), rs.getString("nguoi_nhan"),
                rs.getTimestamp("starts_at").toLocalDateTime(), rs.getTimestamp("ends_at").toLocalDateTime(),
                rs.getString("status_code"), docHang(rs.getString("hang_duoc_dung_raw")),
                rs.getBoolean("voucher_boi_thuong"), rs.getInt("so_lan_toi_da_moi_khach"),
                rs.getString("ly_do_boi_thuong"));
    }

    /** `nguoiNhanId` khác NULL là voucher riêng: ghi `recipient_user_id` (DB bắt số lượng 1) và lưu vào kho của khách. */
    public long insert(long shopId, String code, String name, String loaiGiam, BigDecimal giaTri,
            BigDecimal tranGiam, BigDecimal donToiThieu, int soLuong, Long nguoiNhanId,
            LocalDateTime batDau, LocalDateTime ketThuc, String trangThai) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO vouchers (shop_id, code, name, discount_type_code, discount_value, max_discount,
                                              min_order_value, total_quantity, recipient_user_id, starts_at, ends_at,
                                              status_code)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .param(1, shopId).param(2, code).param(3, name).param(4, loaiGiam).param(5, giaTri)
                .param(6, tranGiam).param(7, donToiThieu).param(8, soLuong)
                .param(9, nguoiNhanId, java.sql.Types.BIGINT)
                .param(10, batDau).param(11, ketThuc).param(12, trangThai)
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
                               (SELECT COUNT(*) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                              ) AS da_dung,
                               COALESCE((SELECT SUM(o.voucher_discount) FROM orders o WHERE o.voucher_id = v.id AND """ + TINH_LUOT + """
                              ), 0)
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

    private static Map<String, Object> withTierPolicy(Map<String, Object> row) {
        var result = new LinkedHashMap<>(row);
        result.put("hang_duoc_dung", docHang((String) result.remove("hang_duoc_dung_raw")));
        return result;
    }

    private static List<String> docHang(String value) {
        if (value == null || value.isBlank()) return List.of();
        List<String> tiers = Arrays.stream(value.split(",", -1)).map(String::trim).toList();
        if (tiers.size() > HANG_THANH_VIEN.size()
                || tiers.stream().anyMatch(tier -> !HANG_THANH_VIEN.contains(tier))
                || tiers.stream().distinct().count() != tiers.size()) {
            throw new IllegalStateException("Cấu hình hạng voucher không hợp lệ.");
        }
        return tiers;
    }
}

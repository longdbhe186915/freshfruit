package com.group6.freshfruit.repository.auth;

import com.group6.freshfruit.util.TextSearch;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Đọc/ghi users, roles, user_roles. Mọi giá trị người dùng đều đi qua tham số, không nối chuỗi SQL (SEC-03). */
@Repository
public class UserRepository {

    public record Account(long id, String email, String passwordHash, String status) {}

    public record Otp(long id, String tokenHash) {}

    /** Tài khoản đăng ký chưa xác nhận OTP. Cần có token otp_activate để không đụng tài khoản bị Admin tắt. */
    private static final String PENDING = """
            status_code = 'inactive' AND email_verified_at IS NULL AND EXISTS
            (SELECT 1 FROM auth_tokens t WHERE t.user_id = users.id AND t.token_type_code = 'otp_activate')""";

    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> userId(String email) {
        return jdbc.sql("SELECT id FROM users WHERE email = ?").param(email).query(Long.class).optional();
    }

    /** Hệ thống có một cửa hàng. */
    public long shopId() {
        return jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
    }

    /** Chủ shop đang hoạt động đầu tiên: tác giả của phiếu kho do hệ thống tự lập (phiếu kho bắt buộc có người lập). */
    public Optional<Long> ownerId() {
        return jdbc.sql("""
                SELECT u.id FROM users u JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'shop_owner' AND u.status_code = 'active' ORDER BY u.id LIMIT 1""").query(Long.class).optional();
    }

    /** Cửa hàng gắn với tài khoản đang đăng nhập. */
    public Optional<Long> shopIdOf(String email) {
        return jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(email).query(Long.class).optional();
    }

    /** Người dùng gõ số điện thoại hoặc email đều đăng nhập được (hai cột đều duy nhất). */
    public Optional<Account> findByLogin(String login) {
        return jdbc.sql("SELECT id, email, password_hash, status_code FROM users WHERE phone = ? OR email = ?")
                .params(login, login)
                .query((rs, n) -> new Account(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)))
                .optional();
    }

    public List<String> roleCodes(long userId) {
        return jdbc.sql("""
                        SELECT r.code FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                        WHERE ur.user_id = ? AND r.is_active = 1""")
                .param(userId).query(String.class).list();
    }

    public boolean existsByPhone(String phone) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE phone = ?").param(phone).query(Long.class).single() > 0;
    }

    /** SĐT đã thuộc người khác: bỏ qua tài khoản chờ xác nhận của chính email này. */
    public boolean phoneUsed(String phone, String email) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE phone = ? AND NOT (email = ? AND " + PENDING + ")")
                .params(phone, email).query(Long.class).single() > 0;
    }

    /** Email đã thuộc một tài khoản thật. */
    public boolean emailUsed(String email) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE email = ? AND NOT (" + PENDING + ")")
                .param(email).query(Long.class).single() > 0;
    }

    public Optional<Long> pendingId(String email) {
        return jdbc.sql("SELECT id FROM users WHERE email = ? AND " + PENDING)
                .param(email).query(Long.class).optional();
    }

    public void markPending(long userId) {
        jdbc.sql("UPDATE users SET status_code = 'inactive' WHERE id = ?").param(userId).update();
    }

    public void overwritePending(long userId, String fullName, String phone, String passwordHash) {
        jdbc.sql("UPDATE users SET full_name = ?, phone = ?, password_hash = ? WHERE id = ?")
                .params(fullName, phone, passwordHash, userId).update();
    }

    public void activate(long userId) {
        jdbc.sql("UPDATE users SET status_code = 'active', email_verified_at = UTC_TIMESTAMP(3) WHERE id = ?")
                .param(userId).update();
    }

    /** Mã kích hoạt đăng ký (otp_activate). */
    public boolean otpSentWithin60s(long userId) {
        return otpSentWithin60s(userId, "otp_activate");
    }

    /**
     * Kiểm tra thời hạn gửi lại theo LOẠI mã. Hai luồng OTP không được coi chung:
     * Chỉ áp dụng cho OTP đăng ký (`otp_activate`); lời mời Admin không dùng OTP.
     */
    public boolean otpSentWithin60s(long userId, String tokenType) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM auth_tokens WHERE user_id = ? AND token_type_code = ?
                        AND created_at > UTC_TIMESTAMP(3) - INTERVAL 60 SECOND""")
                .params(userId, tokenType).query(Long.class).single() > 0;
    }

    public void revokeOtps(long userId) {
        revokeOtps(userId, "otp_activate");
    }

    public void revokeOtps(long userId, String tokenType) {
        jdbc.sql("""
                        UPDATE auth_tokens SET revoked_at = UTC_TIMESTAMP(3) WHERE user_id = ?
                        AND token_type_code = ? AND consumed_at IS NULL AND revoked_at IS NULL""")
                .params(userId, tokenType).update();
    }

    /** Ghi cả created_at theo UTC để không phụ thuộc múi giờ của máy chủ MySQL. */
    public void insertOtp(long userId, String tokenHash) {
        insertOtp(userId, tokenHash, "otp_activate");
    }

    public void insertOtp(long userId, String tokenHash, String tokenType) {
        jdbc.sql("""
                        INSERT INTO auth_tokens (user_id, token_type_code, token_hash, created_at, expires_at)
                        VALUES (?, ?, ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3) + INTERVAL 5 MINUTE)""")
                .params(userId, tokenType, tokenHash).update();
    }

    public Optional<Otp> liveOtp(long userId) {
        return liveOtp(userId, "otp_activate");
    }

    public Optional<Otp> liveOtp(long userId, String tokenType) {
        return jdbc.sql("""
                        SELECT id, token_hash FROM auth_tokens WHERE user_id = ? AND token_type_code = ?
                        AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at > UTC_TIMESTAMP(3)
                        ORDER BY id DESC LIMIT 1""")
                .params(userId, tokenType).query((rs, n) -> new Otp(rs.getLong(1), rs.getString(2))).optional();
    }

    /** Giữ một lượt thử trước khi so mã, để nhiều request song song không vượt quá 5 lần. */
    public boolean takeAttempt(long otpId) {
        return jdbc.sql("UPDATE auth_tokens SET attempts = attempts + 1 WHERE id = ? AND attempts < 5")
                .param(otpId).update() == 1;
    }

    public boolean consumeOtp(long otpId) {
        return jdbc.sql("""
                        UPDATE auth_tokens SET consumed_at = UTC_TIMESTAMP(3)
                        WHERE id = ? AND consumed_at IS NULL AND revoked_at IS NULL""")
                .param(otpId).update() == 1;
    }

    public boolean existsByEmail(String email) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE email = ?").param(email).query(Long.class).single() > 0;
    }

    /** Cửa hàng duy nhất của hệ thống; tài khoản nội bộ gắn vào đây, khách thì shop_id = NULL. */
    public Long defaultShopId() {
        return jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).optional().orElse(null);
    }

    public long insertUser(Long shopId, String fullName, String email, String phone, String passwordHash) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO users (shop_id, full_name, email, phone, password_hash, status_code)
                        VALUES (?, ?, ?, ?, ?, 'active')""")
                .params(shopId, fullName, email, phone, passwordHash)
                .update(key);
        return key.getKey().longValue();
    }

    /** Trả 0 nếu mã vai trò không có trong bảng roles. */
    public int addRole(long userId, String roleCode) {
        return jdbc.sql("INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE code = ?")
                .params(userId, roleCode).update();
    }

    /** Mã vai trò đang hoạt động; rỗng nghĩa là mã không hợp lệ hoặc đã bị tắt. */
    public Optional<String> activeRole(String roleCode) {
        return jdbc.sql("SELECT code FROM roles WHERE code = ? AND is_active = 1")
                .param(roleCode).query(String.class).optional();
    }

    /** Tài khoản do Admin tạo: chưa kích hoạt, chưa xác minh email. */
    public long insertInactive(Long shopId, String fullName, String email, String phone, String passwordHash) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO users (shop_id, full_name, email, phone, password_hash, status_code)
                        VALUES (?, ?, ?, ?, ?, 'inactive')""")
                .params(shopId, fullName, email, phone, passwordHash)
                .update(key);
        return key.getKey().longValue();
    }

    /** Thay mật khẩu bằng BCrypt mới; dùng khi Admin gửi lại mật khẩu lời mời. */
    public int changePassword(long userId, String passwordHash) {
        return jdbc.sql("UPDATE users SET password_hash = ? WHERE id = ?")
                .params(passwordHash, userId).update();
    }

    /** Kích hoạt khi khách đặt mật khẩu lần đầu; 0 nghĩa là tài khoản không còn `inactive`. */
    public int activateByPassword(long userId, String passwordHash) {
        return jdbc.sql("""
                        UPDATE users SET password_hash = ?, status_code = 'active', email_verified_at = UTC_TIMESTAMP(3)
                        WHERE id = ? AND status_code = 'inactive'""")
                .params(passwordHash, userId).update();
    }

    /** Thay toàn bộ vai trò bằng đúng một vai trò; chạy trong transaction của service. */
    public void replaceRole(long userId, String roleCode) {
        jdbc.sql("DELETE FROM user_roles WHERE user_id = ?").param(userId).update();
        if (addRole(userId, roleCode) != 1) throw new IllegalStateException("Thiếu vai trò trong bảng roles: " + roleCode);
    }

    // ---------- Màn quản trị tài khoản ----------

    /**
     * Danh sách tài khoản có lọc. Điều kiện NULL = bỏ lọc nên một câu SQL dùng được cho mọi tổ hợp.
     * Không chọn password_hash hay token.
     */
    public List<AdminAccount> search(String tuKhoa, String vaiTro, String trangThai, int limit, int offset) {
        if (tuKhoa == null) {
            return jdbc.sql("""
                            SELECT u.id, u.full_name, u.email, u.phone, u.status_code,
                                   u.email_verified_at IS NOT NULL AS da_xac_minh,
                                   DATE_FORMAT(u.created_at, '%Y-%m-%d') AS ngay_tao,
                                   COALESCE((SELECT GROUP_CONCAT(r.code ORDER BY r.code) FROM user_roles ur
                                             JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = u.id), '') AS vai_tro
                            FROM users u
                            WHERE (? IS NULL OR EXISTS (SELECT 1 FROM user_roles ur2 JOIN roles r2 ON r2.id = ur2.role_id
                                                      WHERE ur2.user_id = u.id AND r2.code = ?))
                              AND (? IS NULL OR u.status_code = ?)
                            ORDER BY u.id DESC
                            LIMIT ? OFFSET ?""")
                    .params(vaiTro, vaiTro, trangThai, trangThai, limit, offset)
                    .query(UserRepository::mapAdmin)
                    .list();
        }
        return searchByRoleAndStatus(vaiTro, trangThai).stream()
                .filter(u -> TextSearch.khopMotTrong(tuKhoa, u.hoTen(), u.email(), u.soDienThoai()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    public long countSearch(String tuKhoa, String vaiTro, String trangThai) {
        if (tuKhoa == null) {
            return jdbc.sql("""
                            SELECT COUNT(*) FROM users u
                            WHERE (? IS NULL OR EXISTS (SELECT 1 FROM user_roles ur2 JOIN roles r2 ON r2.id = ur2.role_id
                                                      WHERE ur2.user_id = u.id AND r2.code = ?))
                              AND (? IS NULL OR u.status_code = ?)""")
                    .params(vaiTro, vaiTro, trangThai, trangThai)
                    .query(Long.class).single();
        }
        return searchByRoleAndStatus(vaiTro, trangThai).stream()
                .filter(u -> TextSearch.khopMotTrong(tuKhoa, u.hoTen(), u.email(), u.soDienThoai()))
                .count();
    }

    private List<AdminAccount> searchByRoleAndStatus(String vaiTro, String trangThai) {
        return jdbc.sql("""
                        SELECT u.id, u.full_name, u.email, u.phone, u.status_code,
                               u.email_verified_at IS NOT NULL AS da_xac_minh,
                               DATE_FORMAT(u.created_at, '%Y-%m-%d') AS ngay_tao,
                               COALESCE((SELECT GROUP_CONCAT(r.code ORDER BY r.code) FROM user_roles ur
                                         JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = u.id), '') AS vai_tro
                        FROM users u
                        WHERE (? IS NULL OR EXISTS (SELECT 1 FROM user_roles ur2 JOIN roles r2 ON r2.id = ur2.role_id
                                                  WHERE ur2.user_id = u.id AND r2.code = ?))
                          AND (? IS NULL OR u.status_code = ?)
                        ORDER BY u.id DESC""")
                .params(vaiTro, vaiTro, trangThai, trangThai)
                .query(UserRepository::mapAdmin)
                .list();
    }

    private static AdminAccount mapAdmin(ResultSet rs, int rowNum) throws SQLException {
        return new AdminAccount(rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                rs.getString("phone"), rs.getString("vai_tro"), rs.getString("status_code"),
                rs.getBoolean("da_xac_minh"), rs.getString("ngay_tao"));
    }

    public Optional<AdminAccount> findForAdmin(long id) {
        return jdbc.sql("""
                        SELECT u.id, u.full_name, u.email, u.phone, u.status_code,
                               u.email_verified_at IS NOT NULL AS da_xac_minh,
                               DATE_FORMAT(u.created_at, '%Y-%m-%d') AS ngay_tao,
                               COALESCE((SELECT GROUP_CONCAT(r.code ORDER BY r.code) FROM user_roles ur
                                         JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = u.id), '') AS vai_tro
                        FROM users u WHERE u.id = ?""")
                .param(id)
                .query((rs, n) -> new AdminAccount(rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                        rs.getString("phone"), rs.getString("vai_tro"), rs.getString("status_code"),
                        rs.getBoolean("da_xac_minh"), rs.getString("ngay_tao")))
                .optional();
    }

    /**
     * Khóa hoặc mở khóa có điều kiện: chỉ đổi khi đang ở đúng trạng thái nguồn.
     * Trả 0 nghĩa là người khác vừa đổi trước — service đổi thành 409.
     */
    public int changeStatus(long userId, String from, String to) {
        return jdbc.sql("UPDATE users SET status_code = ? WHERE id = ? AND status_code = ?")
                .params(to, userId, from).update();
    }

    /** Số tài khoản đang hoạt động còn vai trò đã cho; dùng để chặn mất Admin cuối cùng. */
    public long countActiveWithRole(String roleCode) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM users u JOIN user_roles ur ON ur.user_id = u.id
                        JOIN roles r ON r.id = ur.role_id
                        WHERE r.code = ? AND u.status_code = 'active'""")
                .param(roleCode).query(Long.class).single();
    }

    /** Số điện thoại của một tài khoản; dùng để gom đơn khách vãng lai cùng SĐT trong lịch sử mua. */
    public Optional<String> phoneOf(long userId) {
        return jdbc.sql("SELECT phone FROM users WHERE id = ?").param(userId).query(String.class).optional();
    }

    public Optional<HoSo> findProfile(long userId) {
        return jdbc.sql("SELECT id, full_name, email, phone, avatar_url FROM users WHERE id = ?")
                .param(userId)
                .query((rs, n) -> new HoSo(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)))
                .optional();
    }

    public boolean phoneTakenByOther(String phone, long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM users WHERE phone = ? AND id <> ?")
                .params(phone, userId).query(Long.class).single() > 0;
    }

    public int updateProfile(long userId, String fullName, String phone) {
        return jdbc.sql("UPDATE users SET full_name = ?, phone = ? WHERE id = ?")
                .params(fullName, phone, userId).update();
    }

    public record HoSo(long id, String hoTen, String email, String sdt, String anh) {}

    /** Đã có tài khoản Shop Owner ở bất kỳ trạng thái nào chưa (hệ thống chỉ một cửa hàng). */
    public boolean hasShopOwner() {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM users u JOIN user_roles ur ON ur.user_id = u.id
                        JOIN roles r ON r.id = ur.role_id WHERE r.code = 'shop_owner'""")
                .query(Long.class).single() > 0;
    }

    /** Đọc hoặc ghi users, roles, user_roles, auth_tokens. Mọi giá trị người dùng đều đi qua tham số. */
    public record AdminAccount(long id, String hoTen, String email, String soDienThoai, String vaiTro,
            String trangThai, boolean emailDaXacMinh, String ngayTao) {}
}

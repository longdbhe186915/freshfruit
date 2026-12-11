package com.group6.freshfruit.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Đọc/ghi users, roles, user_roles. Mọi giá trị người dùng đều đi qua tham số, không nối chuỗi SQL (SEC-03). */
@Repository
public class NguoiDungRepository {

    public record Account(long id, String email, String passwordHash, String status) {}

    public record Otp(long id, String tokenHash) {}

    /** Tài khoản đăng ký chưa xác nhận OTP. Cần có token otp_activate để không đụng tài khoản bị Admin tắt. */
    private static final String PENDING = """
            status_code = 'inactive' AND email_verified_at IS NULL AND EXISTS
            (SELECT 1 FROM auth_tokens t WHERE t.user_id = users.id AND t.token_type_code = 'otp_activate')""";

    private final JdbcClient jdbc;

    NguoiDungRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> userId(String email) {
        return jdbc.sql("SELECT id FROM users WHERE email = ?").param(email).query(Long.class).optional();
    }

    /** Hệ thống có một cửa hàng. */
    public long shopId() {
        return jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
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

    public boolean otpSentWithin60s(long userId) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM auth_tokens WHERE user_id = ? AND token_type_code = 'otp_activate'
                        AND created_at > UTC_TIMESTAMP(3) - INTERVAL 60 SECOND""")
                .param(userId).query(Long.class).single() > 0;
    }

    public void revokeOtps(long userId) {
        jdbc.sql("""
                        UPDATE auth_tokens SET revoked_at = UTC_TIMESTAMP(3) WHERE user_id = ?
                        AND token_type_code = 'otp_activate' AND consumed_at IS NULL AND revoked_at IS NULL""")
                .param(userId).update();
    }

    /** Ghi cả created_at theo UTC để không phụ thuộc múi giờ của máy chủ MySQL. */
    public void insertOtp(long userId, String tokenHash) {
        jdbc.sql("""
                        INSERT INTO auth_tokens (user_id, token_type_code, token_hash, created_at, expires_at)
                        VALUES (?, 'otp_activate', ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3) + INTERVAL 5 MINUTE)""")
                .params(userId, tokenHash).update();
    }

    public Optional<Otp> liveOtp(long userId) {
        return jdbc.sql("""
                        SELECT id, token_hash FROM auth_tokens WHERE user_id = ? AND token_type_code = 'otp_activate'
                        AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at > UTC_TIMESTAMP(3)
                        ORDER BY id DESC LIMIT 1""")
                .param(userId).query((rs, n) -> new Otp(rs.getLong(1), rs.getString(2))).optional();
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
}

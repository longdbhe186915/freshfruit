package com.group6.freshfruit.repository.notification;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Hộp thông báo (`notifications`) của từng người dùng. */
@Repository
public class NotificationRepository {

    /** Một thông báo trả cho API danh sách và chi tiết. */
    public record ThongBao(long id, String loai, String tieu_de, String noi_dung, String du_lieu,
            boolean da_doc, Instant thoi_diem_doc, Instant ngay_tao) {}

    private static final String COT = """
            id, type_code, title, body, payload, read_at IS NOT NULL AS da_doc, read_at, created_at
            """;

    private final JdbcClient jdbc;

    NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<ThongBao> list(long userId) {
        return jdbc.sql("SELECT " + COT + " FROM notifications WHERE user_id = ? ORDER BY id DESC LIMIT 100")
                .param(userId)
                .query(NotificationRepository::map)
                .list();
    }

    public long unreadCount(long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND read_at IS NULL")
                .param(userId)
                .query(Long.class)
                .single();
    }

    public Optional<ThongBao> find(long userId, long id) {
        return jdbc.sql("SELECT " + COT + " FROM notifications WHERE id = ? AND user_id = ?")
                .params(id, userId)
                .query(NotificationRepository::map)
                .optional();
    }

    public boolean exists(long userId, long id) {
        return jdbc.sql("SELECT COUNT(*) FROM notifications WHERE id = ? AND user_id = ?")
                .params(id, userId)
                .query(Long.class)
                .single() > 0;
    }

    public int markRead(long userId, long id) {
        return jdbc.sql("UPDATE notifications SET read_at = COALESCE(read_at, NOW(3)) WHERE id = ? AND user_id = ?")
                .params(id, userId)
                .update();
    }

    public int markAllRead(long userId) {
        return jdbc.sql("UPDATE notifications SET read_at = NOW(3) WHERE user_id = ? AND read_at IS NULL")
                .param(userId)
                .update();
    }

    public void insert(long userId, String typeCode, String title, String body, String payloadJson) {
        jdbc.sql("""
                INSERT INTO notifications (user_id, type_code, title, body, payload)
                VALUES (?, ?, ?, ?, CAST(? AS JSON))""")
                .params(userId, typeCode, title, body, payloadJson)
                .update();
    }

    public List<Long> userIdsByRole(String roleCode) {
        return jdbc.sql("""
                SELECT DISTINCT u.id
                FROM users u
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id
                WHERE r.code = ? AND u.status_code = 'active' AND r.is_active = 1""")
                .param(roleCode)
                .query(Long.class)
                .list();
    }

    private static ThongBao map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp readAt = rs.getTimestamp("read_at");
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new ThongBao(
                rs.getLong("id"),
                rs.getString("type_code"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getString("payload"),
                rs.getBoolean("da_doc"),
                readAt == null ? null : readAt.toInstant(),
                createdAt == null ? null : createdAt.toInstant());
    }
}

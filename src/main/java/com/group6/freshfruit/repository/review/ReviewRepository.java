package com.group6.freshfruit.repository.review;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Truy vấn & cập nhật bảng `reviews` qua JdbcClient (chỉ dùng cột đã chuẩn hóa cho demo đánh giá). */
@Repository
public class ReviewRepository {

    public record OrderItemEligibility(
            long orderItemId,
            long orderId,
            Long variantId,
            Long comboId,
            Long productId,
            Long ownerId,
            String orderStatus) {}

    private final JdbcClient jdbc;
    private volatile Boolean hasOrderProductColumns;

    public ReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private boolean extendedSchema() {
        Boolean cached = hasOrderProductColumns;
        if (cached != null) return cached;
        Integer cnt = jdbc.sql("""
                SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reviews'
                  AND COLUMN_NAME IN ('order_id', 'product_id', 'moderated_at')""")
                .query(Integer.class)
                .single();
        boolean ok = cnt != null && cnt == 3;
        if (ok) hasOrderProductColumns = true;
        return ok;
    }

    public Optional<OrderItemEligibility> findOrderItem(long orderItemId) {
        return jdbc.sql("""
                SELECT oi.id AS order_item_id, oi.order_id, oi.variant_id, oi.combo_id,
                       v.product_id, o.user_id AS owner_id, o.status_code AS order_status
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                LEFT JOIN product_variants v ON v.id = oi.variant_id
                WHERE oi.id = ?""")
                .param(orderItemId)
                .query((rs, _) -> new OrderItemEligibility(
                        rs.getLong("order_item_id"),
                        rs.getLong("order_id"),
                        rs.getObject("variant_id", Long.class),
                        rs.getObject("combo_id", Long.class),
                        rs.getObject("product_id", Long.class),
                        rs.getObject("owner_id", Long.class),
                        rs.getString("order_status")))
                .optional();
    }

    public boolean existsForOrderProduct(long orderId, long productId) {
        Integer count = jdbc.sql("""
                SELECT COUNT(*)
                FROM reviews r
                JOIN order_items oi ON oi.id = r.order_item_id
                JOIN product_variants pv ON pv.id = oi.variant_id
                WHERE oi.order_id = ? AND pv.product_id = ?
                  AND r.parent_review_id IS NULL AND r.deleted_at IS NULL""")
                .params(orderId, productId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public Set<Long> reviewedProductIdsByOrder(long orderId) {
        return new HashSet<>(jdbc.sql("""
                SELECT DISTINCT pv.product_id
                FROM reviews r
                JOIN order_items oi ON oi.id = r.order_item_id
                JOIN product_variants pv ON pv.id = oi.variant_id
                WHERE oi.order_id = ? AND r.parent_review_id IS NULL AND r.deleted_at IS NULL""")
                .param(orderId)
                .query(Long.class)
                .list());
    }

    public Map<String, Object> insertReview(long orderItemId, long orderId, long productId,
            long authorId, int rating, String content) {
        var keyHolder = new GeneratedKeyHolder();
        if (extendedSchema()) {
            jdbc.sql("""
                    INSERT INTO reviews (order_item_id, order_id, product_id, author_id, rating, content, is_hidden, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 0, NOW(3), NOW(3))""")
                    .params(orderItemId, orderId, productId, authorId, rating, content)
                    .update(keyHolder, "id");
        } else {
            jdbc.sql("""
                    INSERT INTO reviews (order_item_id, author_id, rating, content, is_hidden, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 0, NOW(3), NOW(3))""")
                    .params(orderItemId, authorId, rating, content)
                    .update(keyHolder, "id");
        }
        long id = keyHolder.getKey().longValue();
        return jdbc.sql("""
                SELECT r.id, r.order_item_id AS dong_don_id, pv.product_id, r.rating AS so_sao, r.content AS noi_dung,
                       DATE_FORMAT(r.created_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS tao_luc
                FROM reviews r
                JOIN order_items oi ON oi.id = r.order_item_id
                JOIN product_variants pv ON pv.id = oi.variant_id
                WHERE r.id = ?""")
                .param(id)
                .query()
                .singleRow();
    }

    public boolean productExists(long productId) {
        Integer count = jdbc.sql("SELECT COUNT(*) FROM products WHERE id = ?")
                .param(productId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public Map<String, Object> publicSummary(long productId) {
        return jdbc.sql("""
                SELECT COUNT(*) AS tong_danh_gia, ROUND(AVG(r.rating), 1) AS diem_trung_binh
                FROM reviews r
                JOIN order_items oi ON oi.id = r.order_item_id
                JOIN product_variants pv ON pv.id = oi.variant_id
                WHERE pv.product_id = ? AND r.parent_review_id IS NULL AND r.is_hidden = 0 AND r.deleted_at IS NULL""")
                .param(productId)
                .query()
                .singleRow();
    }

    public List<Map<String, Object>> publicPage(long productId, int limit, int offset) {
        return jdbc.sql("""
                SELECT r.id, COALESCE(NULLIF(TRIM(u.full_name), ''), 'Khách hàng') AS nguoi_danh_gia,
                       r.rating AS so_sao, r.content AS noi_dung,
                       DATE_FORMAT(r.created_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS tao_luc
                FROM reviews r
                JOIN order_items oi ON oi.id = r.order_item_id
                JOIN product_variants pv ON pv.id = oi.variant_id
                JOIN users u ON u.id = r.author_id
                WHERE pv.product_id = ? AND r.parent_review_id IS NULL AND r.is_hidden = 0 AND r.deleted_at IS NULL
                ORDER BY r.created_at DESC, r.id DESC
                LIMIT ? OFFSET ?""")
                .params(productId, limit, offset)
                .query()
                .listOfRows();
    }

    public long adminCount(Boolean hidden) {
        String filter = hidden == null ? "" : " AND r.is_hidden = " + (hidden ? "1" : "0");
        Long total = jdbc.sql("""
                SELECT COUNT(*) FROM reviews r
                WHERE r.parent_review_id IS NULL AND r.deleted_at IS NULL""" + filter)
                .query(Long.class)
                .single();
        return total == null ? 0L : total;
    }

    public List<Map<String, Object>> adminPage(Boolean hidden, int limit, int offset) {
        String filter = hidden == null ? "" : " AND r.is_hidden = " + (hidden ? "1" : "0");
        String moderatedAtExpr = extendedSchema()
                ? "DATE_FORMAT(r.moderated_at, '%Y-%m-%dT%H:%i:%s.%fZ')"
                : "CASE WHEN r.is_hidden = 1 OR r.moderated_by IS NOT NULL THEN DATE_FORMAT(r.updated_at, '%Y-%m-%dT%H:%i:%s.%fZ') ELSE NULL END";
        return jdbc.sql("""
                SELECT r.id, pv.product_id AS san_pham_id, p.name AS ten_san_pham,
                       oi.order_id, o.order_no AS ma_don,
                       COALESCE(NULLIF(TRIM(au.full_name), ''), 'Khách hàng') AS khach_hang,
                       r.rating AS so_sao, r.content AS noi_dung,
                       DATE_FORMAT(r.created_at, '%%Y-%%m-%%dT%%H:%%i:%%s.%%fZ') AS tao_luc,
                       r.is_hidden AS bi_an, r.moderation_reason AS ly_do_an,
                       mu.full_name AS nguoi_kiem_duyet,
                       %s AS kiem_duyet_luc
                FROM reviews r
                JOIN order_items oi ON oi.id = r.order_item_id
                JOIN orders o ON o.id = oi.order_id
                LEFT JOIN product_variants pv ON pv.id = oi.variant_id
                LEFT JOIN products p ON p.id = pv.product_id
                JOIN users au ON au.id = r.author_id
                LEFT JOIN users mu ON mu.id = r.moderated_by
                WHERE r.parent_review_id IS NULL AND r.deleted_at IS NULL%s
                ORDER BY r.created_at DESC, r.id DESC
                LIMIT ? OFFSET ?""".formatted(moderatedAtExpr, filter))
                .params(limit, offset)
                .query()
                .listOfRows();
    }

    public Optional<Boolean> findHiddenState(long reviewId) {
        return jdbc.sql("""
                SELECT is_hidden FROM reviews
                WHERE id = ? AND parent_review_id IS NULL AND deleted_at IS NULL""")
                .param(reviewId)
                .query((rs, _) -> rs.getBoolean("is_hidden"))
                .optional();
    }

    public int hide(long reviewId, String reason, long actorId) {
        String setTime = extendedSchema() ? ", moderated_at = NOW(3)" : "";
        return jdbc.sql("""
                UPDATE reviews
                SET is_hidden = 1, moderation_reason = ?, moderated_by = ?%s
                WHERE id = ? AND parent_review_id IS NULL AND deleted_at IS NULL AND is_hidden = 0""".formatted(setTime))
                .params(reason, actorId, reviewId)
                .update();
    }

    public int unhide(long reviewId, long actorId) {
        String setTime = extendedSchema() ? ", moderated_at = NOW(3)" : "";
        return jdbc.sql("""
                UPDATE reviews
                SET is_hidden = 0, moderation_reason = NULL, moderated_by = ?%s
                WHERE id = ? AND parent_review_id IS NULL AND deleted_at IS NULL AND is_hidden = 1""".formatted(setTime))
                .params(actorId, reviewId)
                .update();
    }
}

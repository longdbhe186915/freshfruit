import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/**
 * Migration idempotent cho bảng `reviews` (thêm `order_id`, `product_id`, `moderated_at`,
 * backfill từ `order_items`/`product_variants`, kiểm tra dữ liệu trùng/không tương thích
 * trước khi thêm FK, UNIQUE `(order_id, product_id)` và index truy vấn).
 * Dùng `--check` để kiểm tra chỉ đọc, `--apply` để áp dụng.
 */
class UpdateReviewsSchema {
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(DataSourceAutoConfiguration.class)
    static class KetNoi {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || (!"--check".equals(args[0]) && !"--apply".equals(args[0]))) {
            throw new IllegalArgumentException("Usage: --check | --apply");
        }
        boolean apply = "--apply".equals(args[0]);
        try (var context = new SpringApplicationBuilder(KetNoi.class)
                .web(WebApplicationType.NONE)
                .run("--spring.main.banner-mode=off", "--logging.level.root=ERROR");
             var connection = context.getBean(DataSource.class).getConnection()) {
            String db = connection.getCatalog();
            boolean hasOrderId = hasColumn(connection, "order_id");
            boolean hasProductId = hasColumn(connection, "product_id");
            boolean hasModeratedAt = hasColumn(connection, "moderated_at");
            boolean hasUnique = hasIndex(connection, "uq_reviews_order_product");
            boolean hasPublicIdx = hasIndex(connection, "idx_reviews_product_public");
            boolean hasAdminIdx = hasIndex(connection, "idx_reviews_admin_list");
            boolean hasOrderFk = hasConstraint(connection, "fk_reviews_order");
            boolean hasProductFk = hasConstraint(connection, "fk_reviews_product");

            int incompatible = queryInt(connection, """
                    SELECT COUNT(*)
                    FROM reviews r
                    LEFT JOIN order_items oi ON oi.id = r.order_item_id
                    LEFT JOIN product_variants pv ON pv.id = oi.variant_id
                    WHERE r.parent_review_id IS NULL
                      AND (r.order_item_id IS NULL OR oi.id IS NULL OR oi.variant_id IS NULL OR pv.product_id IS NULL)""");
            int duplicates = queryInt(connection, """
                    SELECT COUNT(*) FROM (
                        SELECT oi.order_id, pv.product_id
                        FROM reviews r
                        JOIN order_items oi ON oi.id = r.order_item_id
                        JOIN product_variants pv ON pv.id = oi.variant_id
                        WHERE r.parent_review_id IS NULL
                        GROUP BY oi.order_id, pv.product_id
                        HAVING COUNT(*) > 1
                    ) dup""");
            int invalidHidden = queryInt(connection, """
                    SELECT COUNT(*) FROM reviews
                    WHERE parent_review_id IS NULL AND is_hidden = 1
                      AND (moderated_by IS NULL OR moderation_reason IS NULL OR CHAR_LENGTH(TRIM(moderation_reason)) = 0)""");

            System.out.println("CHECK database=" + db
                    + " order_id=" + hasOrderId
                    + " product_id=" + hasProductId
                    + " moderated_at=" + hasModeratedAt
                    + " unique=" + hasUnique
                    + " incompatible=" + incompatible
                    + " duplicates=" + duplicates
                    + " invalidHidden=" + invalidHidden);

            if (!apply) return;
            if (incompatible > 0 || duplicates > 0 || invalidHidden > 0) {
                throw new IllegalStateException("Cannot apply migration: incompatible="
                        + incompatible + " duplicates=" + duplicates + " invalidHidden=" + invalidHidden);
            }

            if (!hasOrderId) exec(connection, "ALTER TABLE reviews ADD COLUMN order_id BIGINT UNSIGNED NULL AFTER order_item_id");
            if (!hasProductId) exec(connection, "ALTER TABLE reviews ADD COLUMN product_id BIGINT UNSIGNED NULL AFTER order_id");
            if (!hasModeratedAt) exec(connection, "ALTER TABLE reviews ADD COLUMN moderated_at DATETIME(3) NULL AFTER moderation_reason");

            exec(connection, """
                    UPDATE reviews r
                    JOIN order_items oi ON oi.id = r.order_item_id
                    JOIN product_variants pv ON pv.id = oi.variant_id
                    SET r.order_id = COALESCE(r.order_id, oi.order_id),
                        r.product_id = COALESCE(r.product_id, pv.product_id)
                    WHERE r.parent_review_id IS NULL
                      AND (r.order_id IS NULL OR r.product_id IS NULL)""");
            exec(connection, """
                    UPDATE reviews
                    SET moderated_at = COALESCE(updated_at, created_at)
                    WHERE (is_hidden = 1 OR moderated_by IS NOT NULL)
                      AND moderated_at IS NULL""");

            if (!hasOrderFk) exec(connection, "ALTER TABLE reviews ADD CONSTRAINT fk_reviews_order FOREIGN KEY (order_id) REFERENCES orders (id)");
            if (!hasProductFk) exec(connection, "ALTER TABLE reviews ADD CONSTRAINT fk_reviews_product FOREIGN KEY (product_id) REFERENCES products (id)");
            if (!hasUnique) exec(connection, "ALTER TABLE reviews ADD UNIQUE KEY uq_reviews_order_product (order_id, product_id)");
            if (!hasPublicIdx) exec(connection, "ALTER TABLE reviews ADD KEY idx_reviews_product_public (product_id, is_hidden, deleted_at, parent_review_id, created_at, id)");
            if (!hasAdminIdx) exec(connection, "ALTER TABLE reviews ADD KEY idx_reviews_admin_list (is_hidden, created_at, id)");
            System.out.println("APPLIED database=" + db);
        } catch (SQLException e) {
            throw new IllegalStateException("SQL failed: state=" + e.getSQLState() + " code=" + e.getErrorCode());
        }
    }

    private static boolean hasColumn(Connection c, String col) throws SQLException {
        return count(c, "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reviews' AND COLUMN_NAME = ?", col) > 0;
    }

    private static boolean hasIndex(Connection c, String idx) throws SQLException {
        return count(c, "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reviews' AND INDEX_NAME = ?", idx) > 0;
    }

    private static boolean hasConstraint(Connection c, String fk) throws SQLException {
        return count(c, "SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reviews' AND CONSTRAINT_NAME = ?", fk) > 0;
    }

    private static int count(Connection c, String sql, String param) throws SQLException {
        try (var ps = c.prepareStatement(sql)) {
            ps.setString(1, param);
            try (var rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static int queryInt(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void exec(Connection c, String sql) throws SQLException {
        try (var st = c.createStatement()) {
            st.execute(sql);
        }
    }
}

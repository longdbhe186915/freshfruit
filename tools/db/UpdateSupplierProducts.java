import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/** Migration idempotent: tạo bảng supplier_products (nhiều-nhiều) và chép cặp cũ từ products.supplier_id, phiếu mua. Không xóa gì. */
class UpdateSupplierProducts {
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(DataSourceAutoConfiguration.class)
    static class KetNoi {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || !"--apply".equals(args[0])) {
            throw new IllegalArgumentException("--apply");
        }
        try (var context = new SpringApplicationBuilder(KetNoi.class)
                .web(WebApplicationType.NONE)
                .run("--spring.main.banner-mode=off", "--logging.level.root=ERROR");
             var connection = context.getBean(DataSource.class).getConnection()) {
            boolean exists;
            try (var check = connection.prepareStatement("""
                    SELECT COUNT(*) FROM information_schema.TABLES
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'supplier_products'""");
                 var rows = check.executeQuery()) {
                rows.next();
                exists = rows.getInt(1) > 0;
            }
            try (var sql = connection.createStatement()) {
                if (!exists) {
                    sql.execute("""
                            CREATE TABLE supplier_products (
                                supplier_id BIGINT UNSIGNED NOT NULL,
                                product_id BIGINT UNSIGNED NOT NULL,
                                PRIMARY KEY (supplier_id, product_id),
                                KEY idx_supplier_products_product (product_id),
                                CONSTRAINT fk_supplier_products_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
                                CONSTRAINT fk_supplier_products_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE ON UPDATE RESTRICT
                            ) ENGINE=InnoDB""");
                }
                sql.execute("INSERT IGNORE INTO supplier_products (supplier_id, product_id) SELECT supplier_id, id FROM products WHERE supplier_id IS NOT NULL");
                sql.execute("""
                        INSERT IGNORE INTO supplier_products (supplier_id, product_id)
                        SELECT DISTINCT r.supplier_id, l.product_id
                        FROM purchase_receipt_lines l JOIN purchase_receipts r ON r.id = l.receipt_id""");
            }
            try (var count = connection.createStatement(); var rows = count.executeQuery("SELECT COUNT(*) FROM supplier_products")) {
                rows.next();
                System.out.println((exists ? "ALREADY_CREATED" : "APPLIED") + " database=" + connection.getCatalog() + " rows=" + rows.getInt(1));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("SQL failed: state=" + e.getSQLState() + " code=" + e.getErrorCode());
        }
    }
}

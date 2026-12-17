import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/** Migration idempotent: thêm products.supplier_id (NULL, FK suppliers), không sửa dữ liệu hiện có. */
class UpdateProductSupplier {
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
            try (var check = connection.prepareStatement("""
                    SELECT COUNT(*) FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'products' AND COLUMN_NAME = 'supplier_id'""");
                 var rows = check.executeQuery()) {
                rows.next();
                if (rows.getInt(1) > 0) {
                    System.out.println("ALREADY_APPLIED database=" + connection.getCatalog());
                    return;
                }
            }
            try (var alter = connection.createStatement()) {
                alter.execute("ALTER TABLE products ADD COLUMN supplier_id BIGINT UNSIGNED NULL, ADD KEY fk_products_supplier (supplier_id), ADD CONSTRAINT fk_products_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id) ON DELETE RESTRICT ON UPDATE RESTRICT");
            }
            System.out.println("APPLIED database=" + connection.getCatalog());
        } catch (SQLException e) {
            throw new IllegalStateException("SQL failed: state=" + e.getSQLState() + " code=" + e.getErrorCode());
        }
    }
}

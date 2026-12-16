import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/** Migration idempotent: cho phép lots.qr_code NULL (lô nhập ngoài không có QR), không sửa dữ liệu hiện có. */
class UpdateLotQrOptional {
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
                    SELECT COLUMN_TYPE, IS_NULLABLE
                    FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'lots' AND COLUMN_NAME = 'qr_code'""");
                 var rows = check.executeQuery()) {
                if (!rows.next() || !"varchar(100)".equalsIgnoreCase(rows.getString("COLUMN_TYPE"))) {
                    throw new IllegalStateException("lots.qr_code không có hoặc sai kiểu.");
                }
                if ("YES".equals(rows.getString("IS_NULLABLE"))) {
                    System.out.println("ALREADY_APPLIED database=" + connection.getCatalog());
                    return;
                }
            }
            try (var alter = connection.createStatement()) {
                alter.execute("ALTER TABLE lots MODIFY COLUMN qr_code VARCHAR(100) NULL DEFAULT NULL");
            }
            System.out.println("APPLIED database=" + connection.getCatalog());
        } catch (SQLException e) {
            throw new IllegalStateException("SQL failed: state=" + e.getSQLState() + " code=" + e.getErrorCode());
        }
    }
}

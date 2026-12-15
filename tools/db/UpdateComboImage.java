import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/** Migration idempotent: thêm ảnh đại diện cho combo, không sửa dữ liệu hiện có. */
class UpdateComboImage {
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
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'combos' AND COLUMN_NAME = 'image_url'""");
                 var rows = check.executeQuery()) {
                if (rows.next()) {
                    if (!"varchar(500)".equalsIgnoreCase(rows.getString("COLUMN_TYPE"))
                            || !"YES".equals(rows.getString("IS_NULLABLE"))) {
                        throw new IllegalStateException("combos.image_url đã tồn tại nhưng sai kiểu/NULL.");
                    }
                    System.out.println("ALREADY_APPLIED database=" + connection.getCatalog());
                    return;
                }
            }
            try (var alter = connection.createStatement()) {
                alter.execute("ALTER TABLE combos ADD COLUMN image_url VARCHAR(500) NULL DEFAULT NULL");
            }
            System.out.println("APPLIED database=" + connection.getCatalog());
        } catch (SQLException e) {
            throw new IllegalStateException("SQL failed: state=" + e.getSQLState() + " code=" + e.getErrorCode());
        }
    }
}

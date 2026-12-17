import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class UpdateGarden {
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(DataSourceAutoConfiguration.class)
    static class ConnectionConfig {}

    static void show(Statement s, String query) throws SQLException {
        try(var r=s.executeQuery(query)) {
            while(r.next()){
                for(int i=1;i<=r.getMetaData().getColumnCount();i++) System.out.print(r.getString(i)+" ");
                System.out.println();
            }
        }
    }
    static boolean exists(Statement s,String query) throws SQLException {
        try (var r=s.executeQuery(query)) { return r.next(); }
    }
    static boolean column(Statement s,String table,String name) throws SQLException {
        return exists(s,"SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='"+table+"' AND column_name='"+name+"'");
    }
    public static void main(String[] args) throws Exception {
        try(var context=new SpringApplicationBuilder(ConnectionConfig.class).web(WebApplicationType.NONE)
                .run("--spring.main.banner-mode=off","--logging.level.root=OFF");
            var c=context.getBean(DataSource.class).getConnection(); var s=c.createStatement()){
            String totals = "SELECT (SELECT COUNT(*) FROM plant_varieties),(SELECT COUNT(*) FROM crop_cycle_stages),(SELECT COUNT(*) FROM crop_cycles),(SELECT COUNT(*) FROM farm_records),(SELECT COUNT(*) FROM harvests)";
            show(s,totals);
            if (args.length==1 && args[0].equals("--add-fields")) {
                if (exists(s,"SELECT 1 FROM plant_varieties WHERE product_id IS NOT NULL GROUP BY product_id HAVING COUNT(*)>1"))
                    throw new IllegalStateException("Có nhiều giống cùng sản phẩm. Dừng trước khi sửa.");
                if (!column(s,"cultivation_procedures","procedure_type"))
                    s.execute("ALTER TABLE cultivation_procedures ADD procedure_type ENUM('initial','aftercare') NOT NULL DEFAULT 'initial'");
                if (!column(s,"plant_varieties","harvest_type"))
                    s.execute("""
                        ALTER TABLE plant_varieties MODIFY expected_growth_days INT NULL,
                          ADD harvest_type ENUM('single','multiple') NULL,
                          ADD aftercare_procedure_id BIGINT UNSIGNED NULL
                        """);
                if (!column(s,"harvest_proposals","final_harvest"))
                    s.execute("ALTER TABLE harvest_proposals ADD final_harvest BOOLEAN NULL");
                if (!exists(s,"SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='plant_varieties' AND index_name='uq_garden_product'"))
                    s.execute("ALTER TABLE plant_varieties ADD UNIQUE KEY uq_garden_product(product_id), ADD CONSTRAINT fk_garden_care FOREIGN KEY(aftercare_procedure_id) REFERENCES cultivation_procedures(id)");
                s.execute("INSERT INTO categories(shop_id,name,is_visible) SELECT id,'Nhà vườn',1 FROM shops sh WHERE NOT EXISTS(SELECT 1 FROM categories c WHERE c.shop_id=sh.id AND c.name='Nhà vườn')");
            }
            if (args.length==1 && args[0].equals("--stage-rules") &&
                    exists(s,"SELECT 1 FROM information_schema.table_constraints WHERE table_schema=DATABASE() AND table_name='crop_cycle_stages' AND constraint_name='ck_stage_origin'")) {
                if (!exists(s,"SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='crop_cycle_stages' AND index_name='crop_cycle_id_2' GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index)='crop_cycle_id,procedure_stage_id'"))
                    throw new IllegalStateException("Kiểm tra lại tên chỉ mục giai đoạn.");
                s.execute("CREATE TEMPORARY TABLE garden_index_check AS SELECT crop_cycle_id,procedure_stage_id,harvest_id FROM crop_cycle_stages");
                s.execute("ALTER TABLE garden_index_check ADD UNIQUE KEY uq_round_step(crop_cycle_id,procedure_stage_id,(COALESCE(harvest_id,0))), ADD CHECK(procedure_stage_id IS NOT NULL OR harvest_id IS NOT NULL)");
                s.execute("""
                    ALTER TABLE crop_cycle_stages
                      DROP INDEX crop_cycle_id_2, DROP INDEX uq_stage_harvest, DROP CHECK ck_stage_origin,
                      ADD INDEX ix_stage_harvest(harvest_id),
                      ADD UNIQUE KEY uq_round_step(crop_cycle_id,procedure_stage_id,(COALESCE(harvest_id,0))),
                      ADD CONSTRAINT ck_stage_source CHECK(procedure_stage_id IS NOT NULL OR harvest_id IS NOT NULL)
                    """);
            }
            show(s,totals);
            show(s,"SELECT constraint_name FROM information_schema.table_constraints WHERE table_schema=DATABASE() AND table_name='crop_cycle_stages' AND constraint_name IN ('ck_stage_source','uq_round_step','ck_stage_origin')");
            show(s,"SELECT table_name,column_name FROM information_schema.columns WHERE table_schema=DATABASE() AND column_name IN ('harvest_type','aftercare_procedure_id','procedure_type','final_harvest')");
            show(s,"SELECT COUNT(*) FROM categories WHERE name='Nhà vườn'");
            show(s,"SELECT COUNT(*),COUNT(DISTINCT product_id) FROM plant_varieties");
        }
    }
}

import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class UpdateFarmStages {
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
    public static void main(String[] args) throws Exception {
        try(var context=new SpringApplicationBuilder(ConnectionConfig.class).web(WebApplicationType.NONE)
                .run("--spring.main.banner-mode=off","--logging.level.root=OFF");
            var c=context.getBean(DataSource.class).getConnection(); var s=c.createStatement()){
            show(s,"SELECT VERSION(), (SELECT COUNT(*) FROM shops) shops,(SELECT COUNT(*) FROM plant_varieties) varieties,(SELECT COUNT(*) FROM crop_cycles) cycles,(SELECT COUNT(*) FROM farm_records) records");
            show(s,"SELECT table_name,column_name,column_type,collation_name FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name IN ('plant_varieties','crop_cycles','farm_records','procedure_stages','lookup_values','products','cultivation_procedures','crop_cycle_stages') AND column_name IN ('id','type_code','code','product_id','density','default_procedure_id','cycle_stage_id')");
            show(s,"SELECT status_code,COUNT(*) FROM crop_cycles GROUP BY status_code");
            show(s,"SELECT COUNT(*) FROM plant_varieties v JOIN products p ON v.name=p.name AND v.plant_type_id=p.plant_type_id");
            if(args.length==1 && "--apply".equals(args[0])){
                // MySQL tự commit DDL. Kiểm tra từng bước để có thể tiếp tục nếu mất kết nối.
                for(String table: java.util.List.of("plant_varieties","crop_cycles","farm_records")){
                    try(var r=s.executeQuery("SELECT EXISTS(SELECT 1 FROM "+table+")")){
                        r.next();
                        if(r.getBoolean(1) && !c.getMetaData().getColumns(c.getCatalog(),null,"farm_records","cycle_stage_id").next())
                            throw new IllegalStateException("Đã có dữ liệu canh tác. Cần đối chiếu dữ liệu trước khi chuyển đổi.");
                    }
                }
                s.execute("SET SESSION lock_wait_timeout=10");
                try(var r=c.getMetaData().getColumns(c.getCatalog(),null,"plant_varieties","product_id")){
                    if(!r.next()) s.execute("""
                        ALTER TABLE plant_varieties
                          ADD product_id BIGINT UNSIGNED NULL,
                          ADD density DECIMAL(10,4) NULL CHECK (density > 0),
                          ADD default_procedure_id BIGINT UNSIGNED NULL,
                          ADD CONSTRAINT fk_variety_product FOREIGN KEY(product_id) REFERENCES products(id),
                          ADD CONSTRAINT fk_variety_default FOREIGN KEY(default_procedure_id) REFERENCES cultivation_procedures(id)
                        """);
                }
                s.execute("""
                    INSERT INTO lookup_values(type_code,code,label,sort_order) VALUES
                    ('cycle_stage_status','pending','Chưa bắt đầu',1),
                    ('cycle_stage_status','in_progress','Đang thực hiện',2),
                    ('cycle_stage_status','completed','Đã hoàn thành',3),
                    ('cycle_stage_status','skipped','Bỏ qua',4),
                    ('cycle_stage_status','cancelled','Đã hủy',5)
                    ON DUPLICATE KEY UPDATE label=lookup_values.label
                    """);
                s.execute("""
                    CREATE TABLE IF NOT EXISTS crop_cycle_stages (
                      id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
                      crop_cycle_id BIGINT UNSIGNED NOT NULL,
                      procedure_stage_id BIGINT UNSIGNED NOT NULL,
                      seq INT NOT NULL CHECK(seq>0),
                      planned_start_date DATE NOT NULL,
                      planned_end_date DATE NOT NULL,
                      actual_start_date DATE NULL,
                      actual_end_date DATE NULL,
                      status_code VARCHAR(50) NOT NULL DEFAULT 'pending',
                      status_lk VARCHAR(50) GENERATED ALWAYS AS ('cycle_stage_status') STORED,
                      active_cycle BIGINT UNSIGNED GENERATED ALWAYS AS (IF(status_code='in_progress',crop_cycle_id,NULL)) STORED,
                      note VARCHAR(1000),
                      CHECK(planned_start_date<=planned_end_date),
                      CHECK(actual_end_date IS NULL OR actual_start_date IS NULL OR actual_end_date>=actual_start_date),
                      UNIQUE(active_cycle), UNIQUE(crop_cycle_id,seq), UNIQUE(crop_cycle_id,procedure_stage_id),
                      UNIQUE(crop_cycle_id,id),
                      FOREIGN KEY(crop_cycle_id) REFERENCES crop_cycles(id),
                      FOREIGN KEY(procedure_stage_id) REFERENCES procedure_stages(id),
                      FOREIGN KEY(status_lk,status_code) REFERENCES lookup_values(type_code,code)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
                    """);
                try(var r=c.getMetaData().getColumns(c.getCatalog(),null,"farm_records","cycle_stage_id")){
                    if(!r.next()) s.execute("""
                        ALTER TABLE farm_records ADD cycle_stage_id BIGINT UNSIGNED NULL,
                         ADD CONSTRAINT fk_record_cycle_stage FOREIGN KEY(crop_cycle_id,cycle_stage_id)
                         REFERENCES crop_cycle_stages(crop_cycle_id,id)
                        """);
                }
            }
            if(args.length==1 && ("--after-harvest".equals(args[0]) || "--apply".equals(args[0]))) {
                s.execute("SET SESSION lock_wait_timeout=10");
                try(var r=c.getMetaData().getColumns(c.getCatalog(),null,"crop_cycle_stages","harvest_id")) {
                    if(!r.next()) s.execute("""
                        ALTER TABLE crop_cycle_stages
                          MODIFY procedure_stage_id BIGINT UNSIGNED NULL,
                          ADD harvest_id BIGINT UNSIGNED NULL,
                          ADD UNIQUE KEY uq_stage_harvest(harvest_id),
                          ADD CONSTRAINT fk_stage_harvest FOREIGN KEY(harvest_id) REFERENCES harvests(id),
                          ADD CONSTRAINT ck_stage_origin CHECK ((procedure_stage_id IS NULL) <> (harvest_id IS NULL))
                        """);
                }
                show(s,"SELECT column_name,is_nullable FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='crop_cycle_stages' AND column_name IN ('procedure_stage_id','harvest_id')");
                show(s,"SELECT constraint_name FROM information_schema.table_constraints WHERE table_schema=DATABASE() AND table_name='crop_cycle_stages' AND constraint_name IN ('ck_stage_origin','fk_stage_harvest','uq_stage_harvest')");
                show(s,"SELECT CONCAT('harvesting=',COUNT(*)) FROM crop_cycles WHERE status_code='harvesting'");
            }
            show(s,"SELECT COUNT(*) AS states FROM lookup_values WHERE type_code='cycle_stage_status'");
            show(s,"SELECT table_name, constraint_name,referenced_table_name FROM information_schema.referential_constraints WHERE constraint_schema=DATABASE() AND (table_name='crop_cycle_stages' OR constraint_name IN ('fk_record_cycle_stage','fk_variety_product','fk_variety_default'))");
            show(s,"SELECT COUNT(*), COUNT(DISTINCT plant_type_id) FROM products");
            show(s,"SELECT CONCAT('types=',COUNT(*)) FROM plant_types WHERE is_active=1");
            show(s,"SELECT CONCAT('stock_columns=',COUNT(*)) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='lots' AND column_name IN ('sales_paused','unit_cost_per_kg')");
            show(s,"SELECT CONCAT('sale_ready=',COUNT(DISTINCT p.id)) FROM products p JOIN product_variants v ON v.product_id=p.id WHERE p.status_code='on_sale' AND v.status_code='on_sale'");
        }catch(SQLException e){System.err.println("SQL state "+e.getSQLState()+" code "+e.getErrorCode());System.exit(1);}
    }
}

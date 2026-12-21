package com.group6.freshfruit.repository.farm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Nhà kính, giống cây, quy trình canh tác. Tên cột trả thẳng ra JSON (snake_case, khớp static/js/farm-owner).
 * LUỒNG: FarmService -> FarmRepository -> greenhouses, plant_varieties, cultivation_procedures, procedure_stages.
 */
@Repository
public class FarmRepository {

    // cs là bước thực tế của vụ, s là bước mẫu nếu có. Đếm theo thứ tự tạo lô kể cả khi thu cùng ngày.
    public static final String STAGE_NAME = """
            CASE WHEN cs.harvest_id IS NULL THEN s.name ELSE CONCAT('Chăm sóc sau thu hoạch đợt ',
              (SELECT COUNT(*) FROM harvests prev WHERE prev.crop_cycle_id=cs.crop_cycle_id AND prev.id<=cs.harvest_id),IF(s.name IS NULL,'',CONCAT(' · ',s.name))) END
            """;

    public enum DanhSach {
        NHA_KINH("g.id, g.code, g.name, g.area_m2, g.description, g.status_code, "
                + "EXISTS(SELECT 1 FROM greenhouses other WHERE other.shop_id=g.shop_id AND other.id<>g.id AND other.name=g.name) AS duplicate_name, c.id IS NOT NULL AS occupied, c.id AS cycle_id, c.status_code AS cycle_status, "
                + "v.name AS variety_name, p.name AS procedure_name, CAST(c.start_date AS CHAR) AS start_date, "
                + "CAST(c.expected_harvest_date AS CHAR) AS expected_harvest_date",
                "greenhouses g LEFT JOIN crop_cycles c ON c.greenhouse_id = g.id AND c.occupies_greenhouse = 1 "
                + "LEFT JOIN plant_varieties v ON v.id = c.variety_id LEFT JOIN cultivation_procedures p ON p.id = c.procedure_id WHERE g.shop_id = :shop AND (g.code LIKE :q OR g.name LIKE :q)", "g.code"),
        GIONG_CAY("v.harvest_type,v.aftercare_procedure_id,care.name AS care_name, v.id, v.plant_type_id, pr.name, pr.description AS traits, v.expected_growth_days, v.suitable_conditions, v.is_active, "
                + "EXISTS(SELECT 1 FROM crop_cycles c WHERE c.variety_id=v.id AND (c.occupies_greenhouse=1 OR c.status_code NOT IN ('completed','cancelled'))) AS in_use, "
                + "EXISTS(SELECT 1 FROM crop_cycles c WHERE c.variety_id=v.id) AS used, v.density, v.product_id, (SELECT i.url FROM product_images i WHERE i.product_id=pr.id ORDER BY i.is_primary DESC,i.id LIMIT 1) AS photo, pr.name AS product_name, pr.status_code AS product_status, p.id AS procedure_id, p.name AS procedure_name",
                "plant_varieties v JOIN products pr ON pr.id=v.product_id AND pr.shop_id=:shop "
                + "LEFT JOIN cultivation_procedures p ON p.id=v.default_procedure_id LEFT JOIN cultivation_procedures care ON care.id=v.aftercare_procedure_id WHERE pr.name LIKE :q", "v.harvest_type IS NOT NULL,pr.name"),
        QUY_TRINH("p.procedure_type,p.id, p.plant_type_id, p.name, p.version, p.standards_note, p.status_code, (SELECT SUM(expected_days) FROM procedure_stages WHERE procedure_id=p.id) AS days, (SELECT COUNT(*) FROM crop_cycles c WHERE c.procedure_id=p.id "
                + "OR EXISTS (SELECT 1 FROM crop_cycle_stages cs JOIN procedure_stages ps ON ps.id=cs.procedure_stage_id "
                + "WHERE cs.crop_cycle_id=c.id AND ps.procedure_id=p.id)) AS cycles, "
                + "(EXISTS (SELECT 1 FROM crop_cycles c WHERE c.procedure_id = p.id) OR EXISTS "
                + "(SELECT 1 FROM crop_cycle_stages cs JOIN procedure_stages ps ON ps.id=cs.procedure_stage_id WHERE ps.procedure_id=p.id) OR EXISTS "
                + "(SELECT 1 FROM plant_varieties v WHERE v.default_procedure_id=p.id OR v.aftercare_procedure_id=p.id)) AS used",
                "cultivation_procedures p WHERE p.name LIKE :q", "p.name, p.version DESC");

        private final String cot;
        private final String nguon;
        private final String thuTu;

        DanhSach(String cot, String nguon, String thuTu) {
            this.cot = cot;
            this.nguon = nguon;
            this.thuTu = thuTu;
        }
    }

    private final JdbcClient jdbc;

    FarmRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> page(DanhSach d, long shopId, String like, int limit, int offset) {
        return jdbc.sql("SELECT " + d.cot + " FROM " + d.nguon + " ORDER BY " + d.thuTu + " LIMIT :limit OFFSET :offset")
                .param("shop", shopId).param("q", like).param("limit", limit).param("offset", offset)
                .query().listOfRows();
    }

    public long count(DanhSach d, long shopId, String like) {
        return jdbc.sql("SELECT COUNT(*) FROM " + d.nguon).param("shop", shopId).param("q", like)
                .query(Long.class).single();
    }

    public long insert(String sql, Object... params) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql(sql).params(params).update(keys);
        return keys.getKey().longValue();
    }

    public int update(String sql, Object... params) {
        return jdbc.sql(sql).params(params).update();
    }

    public boolean exists(String countSql, Object... params) {
        return jdbc.sql(countSql).params(params).query(Long.class).single() > 0;
    }

    public List<Map<String, Object>> rows(String sql, Object... params) {
        return new ArrayList<>(jdbc.sql(sql).params(params).query().listOfRows());
    }
}

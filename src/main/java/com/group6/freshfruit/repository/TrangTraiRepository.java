package com.group6.freshfruit.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Nhà kính, giống cây, quy trình canh tác. Tên cột trả thẳng ra JSON (snake_case, khớp static/js/farm-owner).
 * LUỒNG: TrangTraiService -> TrangTraiRepository -> greenhouses, plant_varieties, cultivation_procedures, procedure_stages.
 */
@Repository
public class TrangTraiRepository {

    /** Câu SELECT của một danh sách: cột, FROM ... WHERE, ORDER BY. Chỉ dùng hằng số bên dưới, không ghép input. */
    public enum DanhSach {
        NHA_KINH("g.id, g.code, g.name, g.area_m2, g.description, g.status_code, "
                + "EXISTS(SELECT 1 FROM greenhouses other WHERE other.shop_id=g.shop_id AND other.id<>g.id AND other.name=g.name) AS duplicate_name, c.id IS NOT NULL AS occupied, c.id AS cycle_id, c.status_code AS cycle_status, "
                + "v.name AS variety_name, p.name AS procedure_name, CAST(c.start_date AS CHAR) AS start_date, "
                + "CAST(c.expected_harvest_date AS CHAR) AS expected_harvest_date",
                "greenhouses g LEFT JOIN crop_cycles c ON c.greenhouse_id = g.id AND c.occupies_greenhouse = 1 "
                + "LEFT JOIN plant_varieties v ON v.id = c.variety_id LEFT JOIN cultivation_procedures p ON p.id = c.procedure_id WHERE g.shop_id = :shop AND (g.code LIKE :q OR g.name LIKE :q)", "g.code"),
        GIONG_CAY("v.id, v.plant_type_id, v.name, v.traits, v.expected_growth_days, v.suitable_conditions, v.is_active, "
                + "density.value_text AS density, p.id AS procedure_id, p.name AS procedure_name",
                "plant_varieties v LEFT JOIN app_settings density ON density.shop_id = :shop AND density.setting_key = CONCAT('farm_density_',v.id) "
                + "LEFT JOIN app_settings pref ON pref.shop_id = :shop AND pref.setting_key = CONCAT('farm_procedure_',v.id) "
                + "LEFT JOIN cultivation_procedures p ON p.id = CAST(pref.value_text AS UNSIGNED) AND p.plant_type_id = v.plant_type_id WHERE v.name LIKE :q", "v.name"),
        QUY_TRINH("p.id, p.plant_type_id, p.name, p.version, p.standards_note, p.status_code, (SELECT SUM(expected_days) FROM procedure_stages WHERE procedure_id=p.id) AS days, (SELECT COUNT(*) FROM crop_cycles WHERE procedure_id=p.id) AS cycles, "
                + "(EXISTS (SELECT 1 FROM crop_cycles c WHERE c.procedure_id = p.id) OR EXISTS "
                + "(SELECT 1 FROM app_settings a WHERE LEFT(a.setting_key,15) = 'farm_procedure_' AND a.value_text = CAST(p.id AS CHAR))) AS used",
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

    TrangTraiRepository(JdbcClient jdbc) {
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

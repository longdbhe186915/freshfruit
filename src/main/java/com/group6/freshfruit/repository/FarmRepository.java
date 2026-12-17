package com.group6.freshfruit.repository;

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
              (SELECT COUNT(*) FROM harvests prev WHERE prev.crop_cycle_id=cs.crop_cycle_id AND prev.id<=cs.harvest_id)) END
            """;

    // Dùng cùng điều kiện khi hiển thị nút và khi kiểm tra lại trong giao dịch xóa.
    public static final String UNUSED_DRAFT = """
            (v.product_id IS NULL OR (
              pr.status_code='draft' AND pr.created_at=pr.updated_at
              AND pr.plant_type_id=v.plant_type_id AND CAST(pr.name AS BINARY)=CAST(v.name AS BINARY)
              AND CAST(pr.description AS BINARY)=CAST(v.traits AS BINARY)
              AND EXISTS (SELECT 1 FROM categories cat WHERE cat.id=pr.category_id AND cat.shop_id=pr.shop_id
                          AND cat.name='Chờ phân loại' AND cat.is_visible=0)
              AND NOT EXISTS (SELECT 1 FROM plant_varieties other WHERE other.product_id=pr.id AND other.id<>v.id)
              AND NOT EXISTS (SELECT 1 FROM product_variants pv WHERE pv.product_id=pr.id)
              AND NOT EXISTS (SELECT 1 FROM product_images pi WHERE pi.product_id=pr.id)
              AND NOT EXISTS (SELECT 1 FROM product_seasons ps WHERE ps.product_id=pr.id)
              AND NOT EXISTS (SELECT 1 FROM campaign_products cp WHERE cp.product_id=pr.id)
              AND NOT EXISTS (SELECT 1 FROM purchase_receipt_lines pl WHERE pl.product_id=pr.id)
              AND NOT EXISTS (SELECT 1 FROM lots l WHERE l.product_id=pr.id)
            ))
            """;

    /** Câu SELECT của một danh sách: cột, FROM ... WHERE, ORDER BY. Chỉ dùng hằng số bên dưới, không ghép input. */
    public enum DanhSach {
        NHA_KINH("g.id, g.code, g.name, g.area_m2, g.description, g.status_code, "
                + "EXISTS(SELECT 1 FROM greenhouses other WHERE other.shop_id=g.shop_id AND other.id<>g.id AND other.name=g.name) AS duplicate_name, c.id IS NOT NULL AS occupied, c.id AS cycle_id, c.status_code AS cycle_status, "
                + "v.name AS variety_name, p.name AS procedure_name, CAST(c.start_date AS CHAR) AS start_date, "
                + "CAST(c.expected_harvest_date AS CHAR) AS expected_harvest_date",
                "greenhouses g LEFT JOIN crop_cycles c ON c.greenhouse_id = g.id AND c.occupies_greenhouse = 1 "
                + "LEFT JOIN plant_varieties v ON v.id = c.variety_id LEFT JOIN cultivation_procedures p ON p.id = c.procedure_id WHERE g.shop_id = :shop AND (g.code LIKE :q OR g.name LIKE :q)", "g.code"),
        LOAI_CAY("t.id,t.name,t.shelf_life_days,t.is_active,CONCAT('LC',IF(t.id<10,'0',''),t.id) AS code,"
                + "(SELECT COUNT(*) FROM plant_varieties v WHERE v.plant_type_id=t.id) AS varieties,"
                + "(SELECT COUNT(*) FROM plant_varieties v WHERE v.plant_type_id=t.id AND v.is_active=1) AS active_varieties,"
                + "(SELECT COUNT(*) FROM cultivation_procedures c WHERE c.plant_type_id=t.id) AS procedures,"
                + "(SELECT COUNT(*) FROM products p WHERE p.plant_type_id=t.id) AS products",
                "plant_types t WHERE t.name <> 'Trái cây tươi' AND t.name LIKE :q", "t.name"),
        GIONG_CAY(UNUSED_DRAFT + " AS unused_draft, t.is_active AS type_active, t.name AS type_name,v.id, v.plant_type_id, v.name, v.traits, v.expected_growth_days, v.suitable_conditions, v.is_active, "
                + "EXISTS(SELECT 1 FROM crop_cycles c WHERE c.variety_id=v.id AND (c.occupies_greenhouse=1 OR c.status_code NOT IN ('completed','cancelled'))) AS in_use, "
                + "EXISTS(SELECT 1 FROM crop_cycles c WHERE c.variety_id=v.id) AS used, v.density, v.product_id, (SELECT i.url FROM product_images i WHERE i.product_id=pr.id ORDER BY i.is_primary DESC,i.id LIMIT 1) AS photo, pr.name AS product_name, pr.status_code AS product_status, p.id AS procedure_id, p.name AS procedure_name",
                "plant_varieties v JOIN plant_types t ON t.id=v.plant_type_id LEFT JOIN products pr ON pr.id=v.product_id AND pr.shop_id=:shop "
                + "LEFT JOIN cultivation_procedures p ON p.id=v.default_procedure_id WHERE v.name LIKE :q", "v.name"),
        QUY_TRINH("p.id, p.plant_type_id, p.name, p.version, p.standards_note, p.status_code, (SELECT SUM(expected_days) FROM procedure_stages WHERE procedure_id=p.id) AS days, (SELECT COUNT(*) FROM crop_cycles WHERE procedure_id=p.id) AS cycles, "
                + "(EXISTS (SELECT 1 FROM crop_cycles c WHERE c.procedure_id = p.id) OR EXISTS "
                + "(SELECT 1 FROM plant_varieties v WHERE v.default_procedure_id=p.id)) AS used",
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

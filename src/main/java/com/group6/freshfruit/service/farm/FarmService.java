package com.group6.freshfruit.service.farm;

import static com.group6.freshfruit.repository.farm.FarmRepository.DanhSach.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.farm.FarmRequest.*;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.farm.FarmRepository;
import com.group6.freshfruit.repository.farm.FarmRepository.DanhSach;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc: mã nhà kính không trùng; quy trình đã dùng cho mùa vụ thì không sửa hoặc xóa.
 * LUỒNG: farm-owner/*.js -> FarmController -> FarmService -> FarmRepository.
 */
@Service
@Transactional
public class FarmService {

    private final FarmRepository farm;
    private final ProductRepository products;

    FarmService(FarmRepository farm, ProductRepository products) {
        this.farm = farm;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> page(DanhSach list, int page, int size, String keyword) {
        int limit = Math.min(Math.max(size, 1), 100);
        int offset = (Math.min(Math.max(page, 1), 100_000) - 1) * limit;
        String like = "%" + keyword.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        long shop = products.shopId();
        return Map.of("data", farm.page(list, shop, like, limit, offset),
                "meta", Map.of("tong", farm.count(list, shop, like)));
    }

    // ---------- Nhà kính ----------

    public long createGreenhouse(NhaKinh f) {
        String code = "NK-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        return farm.insert("INSERT INTO greenhouses (shop_id, code, name, area_m2, description, status_code) VALUES (?, ?, ?, ?, ?, 'active')",
                products.shopId(), code, f.name().trim(), f.area_m2(), text(f.description()));
    }

    public void updateGreenhouse(long id, NhaKinh f) {
        requireGreenhouse(id);
        if (occupied(id) && !farm.exists("SELECT COUNT(*) FROM greenhouses WHERE id = ? AND area_m2 = ?", id, f.area_m2())) {
            throw ApiException.conflict("area_m2", "Không thể đổi diện tích khi đang trồng.");
        }
        farm.update("UPDATE greenhouses SET name = ?, area_m2 = ?, description = ? WHERE id = ?",
                f.name().trim(), f.area_m2(), text(f.description()), id);
    }

    public void setGreenhouseStatus(long id, String status) {
        requireGreenhouse(id);
        if (!"active".equals(status) && occupied(id)) {
            throw ApiException.conflict("status_code", "Nhà kính đang có mùa vụ, chưa thể ngừng hoặc bảo trì.");
        }
        farm.update("UPDATE greenhouses SET status_code = ? WHERE id = ?", status, id);
    }

    private boolean occupied(long id) {
        return !farm.rows("SELECT id FROM crop_cycles WHERE greenhouse_id = ? AND occupies_greenhouse = 1 FOR UPDATE", id).isEmpty();
    }

    private void requireGreenhouse(long id) {
        if (farm.rows("SELECT id FROM greenhouses WHERE id = ? AND shop_id = ? FOR UPDATE", id, products.shopId()).isEmpty()) {
            throw ApiException.notFound("Không có nhà kính này.");
        }
    }

    // ---------- Giống cây ----------

    long genericType() {
        var types=farm.rows("SELECT id FROM plant_types WHERE name='Trái cây tươi' AND is_active=1");
        if (types.isEmpty()) throw ApiException.conflict(null,"Thiếu loại mặc định của hệ thống.");
        return ((Number)types.getFirst().get("id")).longValue();
    }

    public void updateVariety(long id, GiongCay f) {
        var rows=farm.rows("SELECT v.*,p.name AS product_name FROM plant_varieties v JOIN products p ON p.id=v.product_id WHERE v.id=? AND p.shop_id=? FOR UPDATE",id,products.shopId());
        if (rows.isEmpty()) throw ApiException.notFound("Không có giống liên kết sản phẩm.");
        var v=rows.getFirst();
        boolean multiple="multiple".equals(f.harvest_type());
        if (multiple != (f.aftercare_procedure_id()!=null))
            throw ApiException.invalid("aftercare_procedure_id","Chỉ giống thu nhiều lần mới cần quy trình chăm sóc.");
        if (v.get("harvest_type") != null && !Objects.equals(v.get("harvest_type"), f.harvest_type())
                && !farm.rows("SELECT id FROM crop_cycles WHERE variety_id=? AND "
                    + "(occupies_greenhouse=1 OR status_code NOT IN ('completed','cancelled')) LIMIT 1 FOR UPDATE", id).isEmpty())
            throw ApiException.conflict("harvest_type","Chỉ đổi hình thức thu khi không còn kế hoạch hoặc mùa vụ đang thực hiện.");
        requirePurpose(f.procedure_id(),"initial",v,"default_procedure_id");
        if (multiple) requirePurpose(f.aftercare_procedure_id(),"aftercare",v,"aftercare_procedure_id");
        farm.update("UPDATE plant_varieties SET is_active=IF(harvest_type IS NULL,1,is_active),density=?,expected_growth_days=?,"
                +"harvest_type=?,default_procedure_id=?,aftercare_procedure_id=? WHERE id=?",
                f.density(), f.expected_growth_days(), f.harvest_type(), f.procedure_id(), f.aftercare_procedure_id(), id);
    }

    private static String words(String text) {
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
                .strip().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    static boolean matchesGroup(String variety, String procedure) {
        String[] parts = words(procedure).split(" · ", 2);
        return parts.length == 2 && (words(variety) + " ").startsWith(parts[0] + " ");
    }

    void validateGroup(String name) {
        var varieties = farm.rows("SELECT p.name FROM plant_varieties v JOIN products p ON p.id=v.product_id WHERE p.shop_id=?", products.shopId());
        if (varieties.stream().noneMatch(v -> matchesGroup(v.get("name").toString(), name)))
            throw ApiException.invalid("name","Dùng định dạng Nhóm cây · Tên quy trình. Nhóm phải là phần đầu tên giống.");
    }

    private void requirePurpose(long id,String purpose,Map<String,Object> variety,String key) {
        var rows = farm.rows("SELECT name FROM cultivation_procedures WHERE id=? AND status_code='active' AND procedure_type=? FOR UPDATE",id,purpose);
        if (rows.isEmpty()) throw ApiException.invalid("procedure_id","Kiểm tra lại mục đích và trạng thái quy trình.");
        if (!String.valueOf(id).equals(String.valueOf(variety.get(key)))
                && !matchesGroup(variety.get("product_name").toString(), rows.getFirst().get("name").toString()))
            throw ApiException.invalid("initial".equals(purpose) ? "procedure_id" : key,"Nhóm cây của quy trình không khớp tên giống.");
    }

    public void setVarietyActive(long id, boolean active) {
        var rows=farm.rows("SELECT harvest_type FROM plant_varieties WHERE id=? FOR UPDATE",id);
        if (rows.isEmpty()) throw ApiException.notFound("Không có giống cây này.");
        if (active && rows.getFirst().get("harvest_type")==null)
            throw ApiException.conflict(null,"Bổ sung dữ liệu giống trước khi kích hoạt.");
        if (!active && !farm.rows("SELECT id FROM crop_cycles WHERE variety_id=? AND (occupies_greenhouse=1 OR status_code NOT IN ('completed','cancelled')) LIMIT 1 FOR UPDATE",id).isEmpty())
            throw ApiException.conflict(null,"Giống còn trong kế hoạch, mùa vụ hoặc nhà kính đang sử dụng.");
        farm.update("UPDATE plant_varieties SET is_active = ? WHERE id = ?", active, id);
    }

    // ---------- Quy trình ----------

    @Transactional(readOnly = true)
    public Map<String, Object> procedure(long id) {
        var found = farm.rows("SELECT id, procedure_type, name, version, standards_note, status_code FROM cultivation_procedures WHERE id = ?", id);
        if (found.isEmpty()) throw ApiException.notFound("Không có quy trình này.");
        var result = new java.util.LinkedHashMap<>(found.get(0));
        result.put("applied", farm.rows("SELECT c.id, g.name AS greenhouse_name, v.name AS variety_name FROM crop_cycles c "
                + "JOIN greenhouses g ON g.id=c.greenhouse_id JOIN plant_varieties v ON v.id=c.variety_id "
                + "WHERE c.shop_id=? AND (c.procedure_id=? OR EXISTS (SELECT 1 FROM crop_cycle_stages cs "
                + "JOIN procedure_stages ps ON ps.id=cs.procedure_stage_id WHERE cs.crop_cycle_id=c.id AND ps.procedure_id=?)) "
                + "ORDER BY c.id DESC", products.shopId(), id, id));
        result.put("stages", farm.rows("SELECT id, seq, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide "
                + "FROM procedure_stages WHERE procedure_id = ? ORDER BY seq", id));
        return result;
    }

    public long createProcedure(QuyTrinh f) {
        validateGroup(f.name());
        long type=genericType();
        if (farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?", type, f.name().trim())) {
            throw ApiException.conflict("name", "Quy trình đã tồn tại.");
        }
        long id = farm.insert("INSERT INTO cultivation_procedures (plant_type_id, name, version, standards_note, status_code, procedure_type) "
                + "VALUES (?, ?, 1, ?, 'active', ?)", type, f.name().trim(), text(f.standards_note()), f.procedure_type());
        saveStages(id, f.stages());
        return id;
    }

    private Map<String, Object> unusedProcedure(long id) {
        var rows = farm.rows("SELECT name, plant_type_id FROM cultivation_procedures WHERE id = ? FOR UPDATE", id);
        if (rows.isEmpty()) throw ApiException.notFound("Không có quy trình này.");
        if (!farm.rows("SELECT id FROM crop_cycles WHERE procedure_id = ? LIMIT 1 FOR UPDATE", id).isEmpty()
                || !farm.rows("SELECT cs.id FROM crop_cycle_stages cs JOIN procedure_stages ps ON ps.id=cs.procedure_stage_id "
                    + "WHERE ps.procedure_id=? LIMIT 1 FOR UPDATE", id).isEmpty()) {
            throw ApiException.conflict(null, "Quy trình đã áp dụng cho mùa vụ, không thể sửa hoặc xóa.");
        }
        if (!farm.rows("SELECT id FROM plant_varieties WHERE default_procedure_id=? OR aftercare_procedure_id=? LIMIT 1 FOR UPDATE", id,id).isEmpty()) {
            throw ApiException.conflict(null, "Hãy gỡ quy trình khỏi giống cây trước.");
        }
        return rows.getFirst();
    }

    public void deleteProcedure(long id) {
        unusedProcedure(id);
        farm.update("DELETE FROM procedure_stages WHERE procedure_id = ?", id);
        farm.update("DELETE FROM cultivation_procedures WHERE id = ?", id);
    }

    public void updateProcedure(long id, QuyTrinh f) {
        validateGroup(f.name());
        var current = unusedProcedure(id);
        if (!Objects.equals(current.get("name"),f.name().trim()) && farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE name=? AND id<>?",f.name().trim(),id))
            throw ApiException.conflict("name","Quy trình đã tồn tại.");
        farm.update("UPDATE cultivation_procedures SET procedure_type=?,name=?,standards_note=? WHERE id=?",
                f.procedure_type(),f.name().trim(),text(f.standards_note()),id);
        farm.update("DELETE FROM procedure_stages WHERE procedure_id = ?", id);
        saveStages(id, f.stages());
    }

    private void saveStages(long procedureId, List<GiaiDoan> stages) {
        int seq = 1;
        for (var s : stages) {
            farm.update("INSERT INTO procedure_stages (procedure_id, seq, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    procedureId, seq++, s.name().trim(), s.expected_days(), text(s.watering_guide()),
                    text(s.fertilizing_guide()), text(s.pest_guide()), text(s.environment_guide()));
        }
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }
}

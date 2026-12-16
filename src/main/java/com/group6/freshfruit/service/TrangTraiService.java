package com.group6.freshfruit.service;

import static com.group6.freshfruit.repository.TrangTraiRepository.DanhSach.*;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.TrangTraiRequest.*;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.TrangTraiRepository;
import com.group6.freshfruit.repository.TrangTraiRepository.DanhSach;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc: mã nhà kính không trùng; quy trình đã dùng cho mùa vụ thì không sửa hoặc xóa.
 * LUỒNG: farm-owner/*.js -> TrangTraiController -> TrangTraiService -> TrangTraiRepository.
 */
@Service
@Transactional
public class TrangTraiService {

    private static final tools.jackson.databind.ObjectMapper SOURCE_JSON = new tools.jackson.databind.json.JsonMapper();

    static Map<String, Object> withSource(Map<String, Object> row) {
        if (row.get("seed_source") == null) return row;
        var copy = new java.util.LinkedHashMap<>(row);
        copy.put("seed_source", SOURCE_JSON.readValue(row.get("seed_source").toString(), NguonGiong.class));
        return copy;
    }

    static void saveSource(TrangTraiRepository farm, long shop, String key, NguonGiong source) {
        if (source == null) {
            farm.update("DELETE FROM app_settings WHERE shop_id = ? AND setting_key = ?", shop, key);
            return;
        }
        String value = SOURCE_JSON.writeValueAsString(source);
        if (value.length() > 1000) throw LoiApiException.invalid("seed_source", "Thông tin nguồn giống quá dài.");
        farm.update("INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description) "
                + "VALUES (?, ?, ?, 'text', 'Nguồn giống') AS incoming ON DUPLICATE KEY UPDATE value_text = incoming.value_text",
                shop, key, value);
    }

    private final TrangTraiRepository farm;
    private final SanPhamRepository products;

    TrangTraiService(TrangTraiRepository farm, SanPhamRepository products) {
        this.farm = farm;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> page(DanhSach list, int page, int size, String keyword) {
        int limit = Math.min(Math.max(size, 1), 100);
        int offset = (Math.min(Math.max(page, 1), 100_000) - 1) * limit;
        String like = "%" + keyword.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        long shop = products.shopId();
        return Map.of("data", farm.page(list, shop, like, limit, offset).stream().map(TrangTraiService::withSource).toList(),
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
            throw LoiApiException.conflict("area_m2", "Không thể đổi diện tích khi đang trồng.");
        }
        farm.update("UPDATE greenhouses SET name = ?, area_m2 = ?, description = ? WHERE id = ?",
                f.name().trim(), f.area_m2(), text(f.description()), id);
    }

    public void setGreenhouseStatus(long id, String status) {
        requireGreenhouse(id);
        if (!"active".equals(status) && occupied(id)) {
            throw LoiApiException.conflict("status_code", "Nhà kính đang có mùa vụ, chưa thể ngừng hoặc bảo trì.");
        }
        farm.update("UPDATE greenhouses SET status_code = ? WHERE id = ?", status, id);
    }

    private boolean occupied(long id) {
        return !farm.rows("SELECT id FROM crop_cycles WHERE greenhouse_id = ? AND occupies_greenhouse = 1 FOR UPDATE", id).isEmpty();
    }

    private void requireGreenhouse(long id) {
        if (farm.rows("SELECT id FROM greenhouses WHERE id = ? AND shop_id = ? FOR UPDATE", id, products.shopId()).isEmpty()) {
            throw LoiApiException.notFound("Không có nhà kính này.");
        }
    }

    // ---------- Giống cây ----------

    public long createVariety(GiongCay f) {
        checkVariety(f, 0);
        long id = farm.insert("INSERT INTO plant_varieties (plant_type_id, name, traits, expected_growth_days, suitable_conditions, is_active) VALUES (?, ?, ?, ?, ?, 1)",
                f.plant_type_id(), f.name().trim(), f.traits().trim(), f.expected_growth_days(), text(f.suitable_conditions()));
        saveSettings(id, f);
        return id;
    }

    public void updateVariety(long id, GiongCay f) {
        requireVariety(id);
        checkVariety(f, id);
        if (!farm.rows("SELECT v.id FROM plant_varieties v JOIN crop_cycles c ON c.variety_id = v.id "
                + "WHERE v.id = ? AND (v.plant_type_id <> ? OR BINARY v.name <> BINARY ?) LIMIT 1 FOR UPDATE",
                id, f.plant_type_id(), f.name().trim()).isEmpty()) {
            throw LoiApiException.conflict("name", "Giống đã lập vụ, không được đổi tên hoặc loại cây.");
        }
        farm.update("UPDATE plant_varieties SET plant_type_id = ?, name = ?, traits = ?, expected_growth_days = ?, suitable_conditions = ? WHERE id = ?",
                f.plant_type_id(), f.name().trim(), f.traits().trim(), f.expected_growth_days(), text(f.suitable_conditions()), id);
        saveSettings(id, f);
    }

    private void saveSettings(long id, GiongCay f) {
        if (f.procedure_id() != null && farm.rows("SELECT id FROM cultivation_procedures WHERE id = ? AND plant_type_id = ? "
                + "AND status_code = 'active' FOR UPDATE", f.procedure_id(), f.plant_type_id()).isEmpty()) {
            throw LoiApiException.invalid("procedure_id", "Quy trình phải đang hoạt động và cùng loại cây.");
        }
        long shop = products.shopId();
        String upsert = "INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description) "
                + "VALUES (?, ?, ?, ?, ?) AS new_value ON DUPLICATE KEY UPDATE value_text = new_value.value_text";
        farm.update(upsert, shop, "farm_density_" + id, f.density().toPlainString(), "decimal", "Mật độ cây/m² của giống");
        if (f.procedure_id() == null) {
            farm.update("DELETE FROM app_settings WHERE shop_id = ? AND setting_key = ?", shop, "farm_procedure_" + id);
        } else {
            farm.update(upsert, shop, "farm_procedure_" + id, f.procedure_id().toString(), "int", "Quy trình mặc định của giống");
        }
    }

    public void setVarietyActive(long id, boolean active) {
        requireVariety(id);
        farm.update("UPDATE plant_varieties SET is_active = ? WHERE id = ?", active, id);
    }

    private void requireVariety(long id) {
        if (!farm.exists("SELECT COUNT(*) FROM plant_varieties WHERE id = ?", id)) {
            throw LoiApiException.notFound("Không có giống cây này.");
        }
    }

    private void checkVariety(GiongCay f, long exceptId) {
        requirePlantType(f.plant_type_id());
        if (farm.exists("SELECT COUNT(*) FROM plant_varieties WHERE plant_type_id = ? AND name = ? AND id <> ?",
                f.plant_type_id(), f.name().trim(), exceptId)) {
            throw LoiApiException.conflict("name", "Giống cây đã có trong loại cây này.");
        }
    }

    private void requirePlantType(long id) {
        if (!farm.exists("SELECT COUNT(*) FROM plant_types WHERE id = ?", id)) {
            throw LoiApiException.invalid("plant_type_id", "Loại cây không tồn tại.");
        }
    }

    // ---------- Quy trình ----------

    @Transactional(readOnly = true)
    public Map<String, Object> procedure(long id) {
        var found = farm.rows("SELECT id, plant_type_id, name, version, standards_note, status_code FROM cultivation_procedures WHERE id = ?", id);
        if (found.isEmpty()) throw LoiApiException.notFound("Không có quy trình này.");
        var result = new java.util.LinkedHashMap<>(found.get(0));
        result.put("applied", farm.rows("SELECT c.id, g.name AS greenhouse_name, v.name AS variety_name FROM crop_cycles c "
                + "JOIN greenhouses g ON g.id=c.greenhouse_id JOIN plant_varieties v ON v.id=c.variety_id "
                + "WHERE c.shop_id=? AND c.procedure_id=? ORDER BY c.id DESC", products.shopId(), id));
        result.put("stages", farm.rows("SELECT id, seq, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide "
                + "FROM procedure_stages WHERE procedure_id = ? ORDER BY seq", id));
        return result;
    }

    public long createProcedure(QuyTrinh f) {
        requirePlantType(f.plant_type_id());
        if (farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?", f.plant_type_id(), f.name().trim())) {
            throw LoiApiException.conflict("name", "Quy trình đã tồn tại.");
        }
        long id = farm.insert("INSERT INTO cultivation_procedures (plant_type_id, name, version, standards_note, status_code) "
                + "VALUES (?, ?, 1, ?, 'active')", f.plant_type_id(), f.name().trim(), text(f.standards_note()));
        saveStages(id, f.stages());
        return id;
    }

    private Map<String, Object> unusedProcedure(long id) {
        var rows = farm.rows("SELECT name, plant_type_id FROM cultivation_procedures WHERE id = ? FOR UPDATE", id);
        if (rows.isEmpty()) throw LoiApiException.notFound("Không có quy trình này.");
        if (!farm.rows("SELECT id FROM crop_cycles WHERE procedure_id = ? LIMIT 1 FOR UPDATE", id).isEmpty()) {
            throw LoiApiException.conflict(null, "Quy trình đã áp dụng cho mùa vụ, không thể sửa hoặc xóa.");
        }
        if (!farm.rows("SELECT id FROM app_settings WHERE LEFT(setting_key,15) = 'farm_procedure_' AND value_text = ? LIMIT 1 FOR UPDATE",
                Long.toString(id)).isEmpty()) {
            throw LoiApiException.conflict(null, "Hãy gỡ quy trình khỏi giống cây trước.");
        }
        return rows.getFirst();
    }

    public void deleteProcedure(long id) {
        unusedProcedure(id);
        farm.update("DELETE FROM procedure_stages WHERE procedure_id = ?", id);
        farm.update("DELETE FROM cultivation_procedures WHERE id = ?", id);
    }

    public void updateProcedure(long id, QuyTrinh f) {
        var current = unusedProcedure(id);
        requirePlantType(f.plant_type_id());
        boolean renamed = !Objects.equals(current.get("name"), f.name().trim())
                || ((Number) current.get("plant_type_id")).longValue() != f.plant_type_id();
        if (renamed && farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?",
                f.plant_type_id(), f.name().trim())) {
            throw LoiApiException.conflict("name", "Quy trình đã tồn tại.");
        }
        farm.update("UPDATE cultivation_procedures SET plant_type_id = ?, name = ?, standards_note = ? WHERE id = ?",
                f.plant_type_id(), f.name().trim(), text(f.standards_note()), id);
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

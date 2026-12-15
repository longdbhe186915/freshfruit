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
 * Quy tắc: mã nhà kính không trùng; quy trình đã dùng cho mùa vụ thì không sửa, chỉ tạo phiên bản mới.
 * LUỒNG: farm-owner/*.js -> TrangTraiController -> TrangTraiService -> TrangTraiRepository.
 */
@Service
@Transactional
public class TrangTraiService {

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
        return Map.of("data", farm.page(list, shop, like, limit, offset),
                "meta", Map.of("tong", farm.count(list, shop, like)));
    }

    // ---------- Nhà kính ----------

    public long createGreenhouse(NhaKinh f) {
        checkCode(f.code().trim(), 0);
        return farm.insert("INSERT INTO greenhouses (shop_id, code, name, area_m2, description, status_code) VALUES (?, ?, ?, ?, ?, 'active')",
                products.shopId(), f.code().trim(), f.name().trim(), f.area_m2(), text(f.description()));
    }

    public void updateGreenhouse(long id, NhaKinh f) {
        requireGreenhouse(id);
        checkCode(f.code().trim(), id);
        farm.update("UPDATE greenhouses SET code = ?, name = ?, area_m2 = ?, description = ? WHERE id = ?",
                f.code().trim(), f.name().trim(), f.area_m2(), text(f.description()), id);
    }

    public void setGreenhouseStatus(long id, String status) {
        requireGreenhouse(id);
        farm.update("UPDATE greenhouses SET status_code = ? WHERE id = ?", status, id);
    }

    private void requireGreenhouse(long id) {
        if (!farm.exists("SELECT COUNT(*) FROM greenhouses WHERE id = ? AND shop_id = ?", id, products.shopId())) {
            throw LoiApiException.notFound("Không có nhà kính này.");
        }
    }

    private void checkCode(String code, long exceptId) {
        if (farm.exists("SELECT COUNT(*) FROM greenhouses WHERE shop_id = ? AND code = ? AND id <> ?",
                products.shopId(), code, exceptId)) {
            throw LoiApiException.conflict("code", "Mã nhà kính đã tồn tại.");
        }
    }

    // ---------- Giống cây ----------

    public long createVariety(GiongCay f) {
        checkVariety(f, 0);
        return farm.insert("INSERT INTO plant_varieties (plant_type_id, name, traits, expected_growth_days, suitable_conditions, is_active) VALUES (?, ?, ?, ?, ?, 1)",
                f.plant_type_id(), f.name().trim(), f.traits().trim(), f.expected_growth_days(), f.suitable_conditions().trim());
    }

    public void updateVariety(long id, GiongCay f) {
        requireVariety(id);
        checkVariety(f, id);
        farm.update("UPDATE plant_varieties SET plant_type_id = ?, name = ?, traits = ?, expected_growth_days = ?, suitable_conditions = ? WHERE id = ?",
                f.plant_type_id(), f.name().trim(), f.traits().trim(), f.expected_growth_days(), f.suitable_conditions().trim(), id);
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
        result.put("stages", farm.rows("SELECT id, seq, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide "
                + "FROM procedure_stages WHERE procedure_id = ? ORDER BY seq", id));
        return result;
    }

    /** source_id = null là quy trình mới (phiên bản 1); có source_id là phiên bản kế tiếp của quy trình đó. */
    public long createProcedure(QuyTrinh f) {
        long plantType = f.plant_type_id();
        String name = f.name().trim();
        if (f.source_id() != null) {
            var source = procedure(f.source_id());
            plantType = ((Number) source.get("plant_type_id")).longValue();
            name = (String) source.get("name");
        } else {
            requirePlantType(plantType);
            if (farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?", plantType, name)) {
                throw LoiApiException.conflict("name", "Quy trình đã tồn tại.");
            }
        }
        // Hai người cùng tạo một phiên bản: UNIQUE (plant_type_id, name, version) chặn, API trả 409.
        long id = farm.insert("INSERT INTO cultivation_procedures (plant_type_id, name, version, standards_note, status_code) "
                        + "SELECT ?, ?, COALESCE(MAX(version), 0) + 1, ?, 'active' FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?",
                plantType, name, text(f.standards_note()), plantType, name);
        saveStages(id, f.stages());
        return id;
    }

    public void updateProcedure(long id, QuyTrinh f) {
        var current = procedure(id);
        if (farm.exists("SELECT COUNT(*) FROM crop_cycles WHERE procedure_id = ?", id)) {
            throw LoiApiException.conflict(null, "Quy trình đã dùng cho mùa vụ, hãy tạo phiên bản mới.");
        }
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

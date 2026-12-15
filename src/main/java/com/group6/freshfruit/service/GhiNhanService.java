package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.GhiNhanRequest;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.TrangTraiRepository;
import com.group6.freshfruit.util.ThoiGian;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Nhật ký (log), tình trạng (condition), sự cố (incident) và lịch sử xử lý (incident_action, con của sự cố).
 * Chỉ ghi được khi mùa vụ đã duyệt và chưa kết thúc. Ghi nhật ký đầu tiên chuyển mùa vụ sang growing.
 */
@Service
@Transactional
public class GhiNhanService {

    private static final String OWN = "FROM farm_records r JOIN crop_cycles c ON c.id = r.crop_cycle_id "
            + "LEFT JOIN procedure_stages s ON s.id = r.stage_id WHERE c.shop_id = ? ";
    private static final String COLUMNS = "SELECT r.id, r.crop_cycle_id, r.recorded_at, r.health_note, r.soil_moisture, r.pest_note, "
            + "r.environment_note, r.inputs_used, r.incident_status_code, r.note, s.name AS stage_name ";

    private final TrangTraiRepository farm;
    private final SanPhamRepository products;
    private final NguoiDungRepository users;
    private final ObjectMapper json;

    GhiNhanService(TrangTraiRepository farm, SanPhamRepository products, NguoiDungRepository users, ObjectMapper json) {
        this.farm = farm;
        this.products = products;
        this.users = users;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> page(Long cycleId, String type, int page, int size, String keyword) {
        int limit = Math.min(Math.max(size, 1), 100);
        int offset = (Math.min(Math.max(page, 1), 100_000) - 1) * limit;
        String q = keyword.trim();
        long shop = products.shopId();
        long cycle = cycleId == null ? 0 : cycleId;
        String where = OWN + "AND r.record_type_code = ? AND (? = 0 OR c.id = ?) AND (? = '' OR LOCATE(?, r.note) > 0) ";
        var data = farm.rows(COLUMNS + where + "ORDER BY r.recorded_at DESC, r.id DESC LIMIT ? OFFSET ?",
                shop, type, cycle, cycle, q, q, limit, offset).stream().map(this::local).toList();
        long total = ((Number) farm.rows("SELECT COUNT(*) AS n " + where, shop, type, cycle, cycle, q, q).get(0).get("n")).longValue();
        return Map.of("data", data, "meta", Map.of("tong", total));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> incident(long id) {
        var result = local(requireIncident(id));
        result.put("history", farm.rows("SELECT recorded_at, note, incident_status_code FROM farm_records WHERE id = ? OR parent_record_id = ? ORDER BY recorded_at, id", id, id)
                .stream().map(this::local).toList());
        return result;
    }

    static final List<String> ACTIVITIES = List.of("Tưới nước", "Bón phân", "Tỉa cành", "Làm cỏ",
            "Kiểm tra sâu bệnh", "Thụ phấn", "Tỉa quả", "Bao quả", "Kiểm tra độ ẩm", "Vệ sinh vườn");

    static String diaryNote(List<String> selected, String note) {
        String text = note == null ? "" : note.trim();
        if (selected == null || selected.isEmpty()) {
            require(text, "note");
            return text.startsWith("[Chăm sóc] ") ? "Ghi chú: " + text : text;
        }
        if (!ACTIVITIES.containsAll(selected)) throw LoiApiException.invalid("activities", "Hoạt động không hợp lệ.");
        String actions = String.join(", ", selected.stream().distinct().toList());
        String result = "[Chăm sóc] " + actions + (text.isEmpty() ? "" : "\n" + text);
        if (result.length() > 2000) throw LoiApiException.invalid("note", "Vui lòng rút ngắn ghi chú.");
        return result;
    }

    public long diary(long cycleId, GhiNhanRequest f, String email) {
        String status = requireRunning(cycleId);
        String note = diaryNote(f.activities(), f.note());
        if (f.stage_id() != null && !farm.exists("SELECT COUNT(*) FROM procedure_stages s JOIN crop_cycles c ON c.procedure_id = s.procedure_id "
                + "WHERE s.id = ? AND c.id = ?", f.stage_id(), cycleId)) {
            throw LoiApiException.invalid("stage_id", "Giai đoạn không thuộc quy trình của mùa vụ.");
        }
        long id = insert(cycleId, "log", null, f, null, note, email);
        if ("approved".equals(status)) farm.update("UPDATE crop_cycles SET status_code = 'growing' WHERE id = ?", cycleId);
        return id;
    }

    public long condition(long cycleId, GhiNhanRequest f, String email) {
        requireRunning(cycleId);
        require(f.health_note(), "health_note");
        return insert(cycleId, "condition", null, f, null, f.note(), email);
    }

    public long report(long cycleId, GhiNhanRequest f, String email) {
        requireRunning(cycleId);
        require(f.note(), "note");
        return insert(cycleId, "incident", null, f, "open", f.note(), email);
    }

    /** Field Staff cập nhật biện pháp, kết quả và trạng thái sự cố. */
    public void handle(long id, GhiNhanRequest f, String email) {
        var incident = requireOpen(id);
        require(f.note(), "note");
        require(f.incident_status_code(), "incident_status_code");
        insert(((Number) incident.get("crop_cycle_id")).longValue(), "incident_action", id, f, null, f.note(), email);
        farm.update("UPDATE farm_records SET incident_status_code = ? WHERE id = ?", f.incident_status_code(), id);
    }

    /** Farm Owner yêu cầu bổ sung hoặc đưa hướng xử lý: chỉ thêm vào lịch sử. */
    public void comment(long id, String prefix, GhiNhanRequest f, String email) {
        var incident = requireOpen(id);
        require(f.note(), "note");
        insert(((Number) incident.get("crop_cycle_id")).longValue(), "incident_action", id, f, null, prefix + f.note().trim(), email);
    }

    private long insert(long cycleId, String type, Long parent, GhiNhanRequest f, String incidentStatus, String note, String email) {
        long userId = users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
        String photos = f.photos() == null || f.photos().isEmpty() ? null : json.writeValueAsString(f.photos());
        return farm.insert("INSERT INTO farm_records (crop_cycle_id, record_type_code, stage_id, parent_record_id, recorded_by, recorded_at, "
                        + "health_note, soil_moisture, pest_note, environment_note, inputs_used, incident_status_code, note, photos) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                cycleId, type, "log".equals(type) ? f.stage_id() : null, parent, userId, ThoiGian.nowUtc(),
                blank(f.health_note()), f.soil_moisture(), blank(f.pest_note()), blank(f.environment_note()), blank(f.inputs_used()),
                incidentStatus, note == null ? "" : note.trim(), photos);
    }

    private String requireRunning(long cycleId) {
        var found = farm.rows("SELECT status_code FROM crop_cycles WHERE id = ? AND shop_id = ? FOR UPDATE", cycleId, products.shopId());
        if (found.isEmpty()) throw LoiApiException.notFound("Không có mùa vụ này.");
        String status = (String) found.get(0).get("status_code");
        if (!List.of("approved", "growing", "harvesting").contains(status)) {
            throw LoiApiException.conflict(null, "Mùa vụ chưa duyệt hoặc đã kết thúc.");
        }
        return status;
    }

    private Map<String, Object> requireIncident(long id) {
        var found = farm.rows(COLUMNS + OWN + "AND r.id = ? AND r.record_type_code = 'incident'", products.shopId(), id);
        if (found.isEmpty()) throw LoiApiException.notFound("Không có sự cố này.");
        return found.get(0);
    }

    private Map<String, Object> requireOpen(long id) {
        var incident = requireIncident(id);
        if ("resolved".equals(incident.get("incident_status_code"))) throw LoiApiException.conflict(null, "Sự cố đã xử lý xong.");
        return incident;
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) throw LoiApiException.invalid(field, "Vui lòng nhập trường này.");
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Map<String, Object> local(Map<String, Object> row) {
        var result = new LinkedHashMap<>(row);
        if (row.get("recorded_at") instanceof LocalDateTime utc) result.put("recorded_at", ThoiGian.sangVn(utc));
        return result;
    }
}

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
            + "r.environment_note, r.inputs_used, r.incident_status_code, r.note, s.name AS stage_name, c.status_code AS cycle_status, "
            + "(r.incident_status_code IN ('open','handling') AND c.status_code <> 'cancelled' AND "
            + "COALESCE((SELECT MAX(a.recorded_at) FROM farm_records a WHERE a.parent_record_id=r.id), r.recorded_at) "
            + "<= UTC_TIMESTAMP(3) - INTERVAL 7 DAY) AS overdue ";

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
        var data = farm.rows(COLUMNS + where + "ORDER BY overdue DESC, r.recorded_at DESC, r.id DESC LIMIT ? OFFSET ?",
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

    static final List<String> ACTIVITIES = List.of("Tưới nước", "Bón phân", "Tỉa cành", "Tỉa lá", "Phun thuốc", "Làm cỏ",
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

    public void batch(List<GhiNhanRequest.Dong> entries, String email) {
        var stage = entries.getFirst().diary().stage_id();
        if (stage == null || entries.stream().map(GhiNhanRequest.Dong::cycle_id).distinct().count() != entries.size()
                || entries.stream().anyMatch(e -> !stage.equals(e.diary().stage_id()))) {
            throw LoiApiException.invalid("stage_id", "Chọn các vụ khác nhau cùng giai đoạn.");
        }
        for (var entry : entries.stream().sorted(java.util.Comparator.comparing(GhiNhanRequest.Dong::cycle_id)).toList()) {
            requireRunning(entry.cycle_id());
            var last = farm.rows("SELECT stage_id FROM farm_records WHERE crop_cycle_id=? AND record_type_code='log' "
                    + "AND stage_id IS NOT NULL ORDER BY recorded_at DESC,id DESC LIMIT 1 FOR UPDATE", entry.cycle_id());
            if (!last.isEmpty() && ((Number) last.getFirst().get("stage_id")).longValue() != stage) {
                throw LoiApiException.conflict(null, "Giai đoạn đã thay đổi. Kiểm tra lại vụ #" + entry.cycle_id());
            }
            diary(entry.cycle_id(), entry.diary(), email);
        }
    }

    public void close(long id, GhiNhanRequest f, String email) {
        require(f.note(), "note");
        var found = farm.rows("SELECT status_code FROM crop_cycles WHERE id=? AND shop_id=? FOR UPDATE", id, products.shopId());
        if (found.isEmpty()) throw LoiApiException.notFound("Không có mùa vụ này.");
        String status = found.getFirst().get("status_code").toString();
        if (!List.of("planned", "approved", "growing", "harvesting").contains(status)) {
            throw LoiApiException.conflict(null, "Vụ đã kết thúc.");
        }
        String reason = ("planned".equals(status) ? "[Hủy kế hoạch] " : "[Mất mùa] ") + f.note().trim();
        insert(id, "condition", null, f, null, reason, email);
        farm.update("UPDATE harvest_proposals SET decision_code='rejected', decided_by=?, decided_at=?, decision_reason=? "
                + "WHERE crop_cycle_id=? AND decision_code IS NULL", users.userId(email).orElseThrow(), ThoiGian.nowUtc(),
                "Đã kết thúc vụ. Xem lý do trong hồ sơ mùa vụ.", id);
        farm.update("UPDATE crop_cycles SET status_code='cancelled', occupies_greenhouse=0 WHERE id=?", id);
    }

    public void resolve(long id, GhiNhanRequest f, String email) {
        var incident = requireOpen(id);
        require(f.note(), "note");
        insert(((Number) incident.get("crop_cycle_id")).longValue(), "incident_action", id, f, null,
                "[Chủ vườn xác nhận] " + f.note().trim(), email);
        farm.update("UPDATE farm_records SET incident_status_code='resolved' WHERE id=?", id);
    }

    public long diary(long cycleId, GhiNhanRequest f, String email) {
        String status = requireRunning(cycleId);
        if (f.activities() != null && (f.activities().contains("Bón phân") || f.activities().contains("Phun thuốc"))) {
            require(f.inputs_used(), "inputs_used");
            if (f.inputs_used().trim().chars().noneMatch(Character::isDigit)
                    || f.inputs_used().trim().chars().noneMatch(Character::isLetter)) {
                throw LoiApiException.invalid("inputs_used", "Ghi rõ tên vật tư, liều lượng bằng số và đơn vị đã sử dụng.");
            }
        }
        String note = diaryNote(f.activities(), f.note());
        if (f.stage_id() == null || !farm.exists("SELECT COUNT(*) FROM procedure_stages s JOIN crop_cycles c ON c.procedure_id = s.procedure_id "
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
        LocalDateTime at = ThoiGian.nowUtc();
        if ("log".equals(type)) {
            if (f.performed_at() != null && !f.performed_at().isBlank()) {
                var actual = ThoiGian.docNgay(f.performed_at()).orElseThrow(() -> LoiApiException.invalid("performed_at", "Thời điểm không hợp lệ."));
                if (actual.isAfter(at) || farm.exists("SELECT COUNT(*) FROM crop_cycles WHERE id=? AND start_date>DATE(? + INTERVAL 7 HOUR)", cycleId, actual)) {
                    throw LoiApiException.invalid("performed_at", "Thời điểm phải từ ngày trồng đến hiện tại.");
                }
                at = actual;
            }
            var repeated = farm.rows("SELECT id FROM farm_records WHERE crop_cycle_id=? AND record_type_code='log' "
                    + "AND recorded_by=? AND stage_id <=> ? AND note=? AND inputs_used <=> ? AND pest_note <=> ? "
                    + "AND recorded_at BETWEEN ? - INTERVAL 3 SECOND AND ? + INTERVAL 3 SECOND LIMIT 1 FOR UPDATE",
                    cycleId, userId, f.stage_id(), note, blank(f.inputs_used()), blank(f.pest_note()), at, at);
            if (!repeated.isEmpty()) throw LoiApiException.conflict(null, "Nhật ký trùng thời điểm và nội dung, vui lòng kiểm tra.");
        }
        return farm.insert("INSERT INTO farm_records (crop_cycle_id, record_type_code, stage_id, parent_record_id, recorded_by, recorded_at, "
                        + "health_note, soil_moisture, pest_note, environment_note, inputs_used, incident_status_code, note, photos) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                cycleId, type, "log".equals(type) ? f.stage_id() : null, parent, userId, at,
                blank(f.health_note()), f.soil_moisture(), blank(f.pest_note()), blank(f.environment_note()), blank(f.inputs_used()),
                incidentStatus, note == null ? "" : note.trim(), photos);
    }

    private String requireRunning(long cycleId) {
        var found = farm.rows("SELECT status_code, start_date > DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR) AS future_start FROM crop_cycles WHERE id = ? AND shop_id = ? FOR UPDATE", cycleId, products.shopId());
        if (found.isEmpty()) throw LoiApiException.notFound("Không có mùa vụ này.");
        String status = (String) found.get(0).get("status_code");
        if ("1".equals(String.valueOf(found.getFirst().get("future_start"))) || !List.of("approved", "growing", "harvesting").contains(status)) {
            throw LoiApiException.conflict(null, "Vụ chưa đến ngày trồng, chưa duyệt hoặc đã kết thúc.");
        }
        return status;
    }

    private Map<String, Object> requireIncident(long id) {
        var found = farm.rows(COLUMNS + OWN + "AND r.id = ? AND r.record_type_code = 'incident'", products.shopId(), id);
        if (found.isEmpty()) throw LoiApiException.notFound("Không có sự cố này.");
        return found.get(0);
    }

    private Map<String, Object> requireOpen(long id) {
        var locked = farm.rows("SELECT r.crop_cycle_id FROM farm_records r JOIN crop_cycles c ON c.id=r.crop_cycle_id "
                + "WHERE r.id=? AND c.shop_id=? AND r.record_type_code='incident' FOR UPDATE", id, products.shopId());
        if (locked.isEmpty()) throw LoiApiException.notFound("Không có sự cố này.");
        requireRunning(((Number) locked.getFirst().get("crop_cycle_id")).longValue());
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

package com.group6.freshfruit.service.farm;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.farm.FarmLogRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.farm.FarmRepository;
import com.group6.freshfruit.util.TimeUtil;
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
public class FarmLogService {

    private static final String OWN = "FROM farm_records r JOIN crop_cycles c ON c.id = r.crop_cycle_id "
            + "JOIN greenhouses g ON g.id=c.greenhouse_id AND g.shop_id=c.shop_id JOIN plant_varieties v ON v.id=c.variety_id "
            + "LEFT JOIN procedure_stages s ON s.id = r.stage_id LEFT JOIN crop_cycle_stages cs ON cs.id=r.cycle_stage_id WHERE c.shop_id = ? ";
    private static final String COLUMNS = "SELECT g.code AS greenhouse_code, g.name AS greenhouse_name, v.name AS variety_name, r.id, r.cycle_stage_id, r.stage_id, r.record_type_code, r.crop_cycle_id, r.recorded_at, r.health_note, r.soil_moisture, r.pest_note, "
            + "r.environment_note, r.inputs_used, r.incident_status_code, r.note, " + FarmRepository.STAGE_NAME + " AS stage_name, c.status_code AS cycle_status, "
            + "(r.incident_status_code IN ('open','handling') AND c.status_code <> 'cancelled' AND "
            + "COALESCE((SELECT MAX(a.recorded_at) FROM farm_records a WHERE a.parent_record_id=r.id), r.recorded_at) "
            + "<= UTC_TIMESTAMP(3) - INTERVAL 7 DAY) AS overdue ";

    private final FarmRepository farm;
    private final ProductRepository products;
    private final UserRepository users;
    private final ObjectMapper json;

    FarmLogService(FarmRepository farm, ProductRepository products, UserRepository users, ObjectMapper json) {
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
        var history = farm.rows("SELECT recorded_at, note, photos, parent_record_id, incident_status_code FROM farm_records WHERE id = ? OR parent_record_id = ? ORDER BY recorded_at, id", id, id)
                .stream().map(this::local).toList();
        history.forEach(h -> h.put("photos", TraceabilityService.urls(json, h.get("photos"))));
        result.put("history", history);
        result.put("pending_harvest", farm.exists("SELECT COUNT(*) FROM harvest_proposals d LEFT JOIN harvests h ON h.proposal_id=d.id "
                + "WHERE d.crop_cycle_id=? AND (d.decision_code IS NULL OR (d.decision_code='approved' AND h.id IS NULL))", result.get("crop_cycle_id")));
        result.put("loss_candidate", lossCandidate(String.valueOf(result.get("note")), history));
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
        if (!ACTIVITIES.containsAll(selected)) throw ApiException.invalid("activities", "Hoạt động không hợp lệ.");
        String actions = String.join(", ", selected.stream().distinct().toList());
        String result = "[Chăm sóc] " + actions + (text.isEmpty() ? "" : "\n" + text);
        if (result.length() > 2000) throw ApiException.invalid("note", "Vui lòng rút ngắn ghi chú.");
        return result;
    }

    // Nhật ký nhập tay không có stage_id. Dòng đầu lưu giai đoạn, phần còn lại là mô tả công khai.
    private static final String PUBLIC = "[Nhật ký QR] ";

    static String manualStage(Object value) {
        if (!(value instanceof String text) || !text.startsWith(PUBLIC)) return null;
        int end = text.indexOf('\n');
        return end > PUBLIC.length() ? text.substring(PUBLIC.length(), end) : null;
    }

    static void unpackDiary(Map<String, Object> row) {
        if (!"log".equals(row.get("record_type_code")) || row.get("stage_id") != null || row.get("cycle_stage_id") != null) return;
        String stage = manualStage(row.get("note"));
        if (stage == null) return;
        String text = row.get("note").toString();
        row.put("stage_name", stage);
        row.put("note", text.substring(text.indexOf('\n') + 1));
    }

    public void transition(long id, long stageId, FarmLogRequest.Transition form) {
        requireRunning(id);
        var today = java.time.LocalDate.now(TimeUtil.VN);
        if (farm.rows("SELECT id FROM crop_cycle_stages WHERE crop_cycle_id=? AND id=? AND status_code='in_progress' FOR UPDATE",
                id, stageId).isEmpty()) throw ApiException.conflict(null, "Giai đoạn chưa mở hoặc đã hoàn thành.");
        if (!"complete".equals(form.action())) throw ApiException.invalid("action", "Thao tác không hợp lệ.");
        if (farm.rows("SELECT id FROM farm_records WHERE crop_cycle_id=? AND cycle_stage_id=? "
                + "AND record_type_code='log' LIMIT 1 FOR UPDATE", id, stageId).isEmpty())
            throw ApiException.conflict(null, "Hãy ghi ít nhất một nhật ký cho giai đoạn này trước khi hoàn thành.");
        farm.update("UPDATE crop_cycle_stages SET status_code='completed',actual_end_date=?,note=? WHERE id=?",
                today, blank(form.note()), stageId);
        // Dịch cả lịch chờ cùng một khoảng, giữ thời lượng mỗi bước và ngày thu dự kiến của vụ.
        var next = farm.rows("SELECT planned_start_date FROM crop_cycle_stages WHERE crop_cycle_id=? "
                + "AND status_code='pending' ORDER BY seq LIMIT 1 FOR UPDATE", id);
        if (!next.isEmpty()) {
            var planned = java.time.LocalDate.parse(next.getFirst().get("planned_start_date").toString());
            long shift = java.time.temporal.ChronoUnit.DAYS.between(planned, today.plusDays(1));
            if (shift != 0) farm.update("""
                    UPDATE crop_cycle_stages SET planned_start_date=DATE_ADD(planned_start_date, INTERVAL ? DAY),
                        planned_end_date=DATE_ADD(planned_end_date, INTERVAL ? DAY)
                    WHERE crop_cycle_id=? AND status_code='pending'
                    """, shift, shift, id);
        }
    }

    public void batch(List<FarmLogRequest.Dong> entries, String email) {
        if (entries.stream().map(FarmLogRequest.Dong::cycle_id).distinct().count() != entries.size())
            throw ApiException.invalid("cycle_id", "Không ghi trùng vụ.");
        DiaryStage shared = null;
        for (var entry : entries.stream().sorted(java.util.Comparator.comparing(FarmLogRequest.Dong::cycle_id)).toList()) {
            DiaryStage template = diaryStage(entry.cycle_id(), entry.diary());
            if (shared != null && !shared.equals(template)) throw ApiException.conflict(null, "Các vụ phải cùng giai đoạn.");
            shared = template;
            insert(entry.cycle_id(), "log", null, entry.diary(), null, entry.diary().note(), email, template.step());
        }
    }

    public void close(long id, FarmLogRequest f, String email) {
        var found = farm.rows("SELECT status_code, start_date > DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR) AS future_start FROM crop_cycles WHERE id=? AND shop_id=? FOR UPDATE", id, products.shopId());
        if (found.isEmpty()) throw ApiException.notFound("Không có mùa vụ này.");
        String status = found.getFirst().get("status_code").toString();
        boolean future = "1".equals(String.valueOf(found.getFirst().get("future_start")));
        if (!"planned".equals(status) && !("approved".equals(status) && future))
            throw ApiException.conflict(null, "Chỉ có thể hủy kế hoạch chưa triển khai.");
        if (!future) require(f.note(), "note");
        insert(id, "condition", null, f, null, future ? "[Hủy kế hoạch]" : "[Hủy kế hoạch] " + f.note().trim(), email);
        finish(id);
    }

    static boolean lossCandidate(String note, List<Map<String,Object>> history) {
        boolean evidence = false, failed = false;
        for (var h : history) {
            if (h.get("photos") instanceof List<?> photos && !photos.isEmpty()) evidence = true;
            if (h.containsKey("parent_record_id") && h.get("parent_record_id") == null) continue;
            String action = String.valueOf(h.get("note"));
            if (action.startsWith("[Cập nhật]")) failed = false;
            if (action.startsWith("[Không thể khắc phục]")) failed = true;
        }
        return evidence && (note.startsWith("[Nghiêm trọng]") || failed);
    }

    public void loss(long id, long incidentId, FarmLogRequest f, String email) {
        require(f.note(), "note");
        requireRunning(id);
        var issue = requireOpen(incidentId);
        if (((Number)issue.get("crop_cycle_id")).longValue() != id || !Boolean.TRUE.equals(incident(incidentId).get("loss_candidate")))
            throw ApiException.conflict(null, "Cần ảnh và sự cố nghiêm trọng hoặc không thể khắc phục của vụ này.");
        if (!farm.rows("SELECT d.id FROM harvest_proposals d LEFT JOIN harvests h ON h.proposal_id=d.id "
                + "WHERE d.crop_cycle_id=? AND (d.decision_code IS NULL OR (d.decision_code='approved' AND h.id IS NULL)) FOR UPDATE", id).isEmpty())
            throw ApiException.conflict(null, "Không thể xác nhận mất mùa khi có đề xuất đang chờ hoặc đã duyệt chưa thu.");
        insert(id,"condition",null,f,null,"[Mất mùa] Sự cố #" + incidentId + " · " + f.note().trim(),email);
        finish(id);
    }

    private void finish(long id) {
        farm.update("UPDATE crop_cycle_stages SET status_code='cancelled',actual_end_date=IF(actual_start_date IS NULL,NULL,?) "
                + "WHERE crop_cycle_id=? AND status_code IN ('pending','in_progress')", java.time.LocalDate.now(TimeUtil.VN), id);
        farm.update("UPDATE crop_cycles SET status_code='cancelled', occupies_greenhouse=0 WHERE id=?", id);
    }

    public long diary(long cycleId, FarmLogRequest f, String email) {
        DiaryStage template = diaryStage(cycleId, f);
        return insert(cycleId, "log", null, f, null, f.note(), email, template.step());
    }

    private record DiaryStage(Long step, long procedure, int sequence) {}

    private DiaryStage diaryStage(long cycleId, FarmLogRequest f) {
        String status = requireRunning(cycleId);
        require(f.note(), "note");
        if (f.cycle_stage_id() == null) throw ApiException.invalid("cycle_stage_id", "Chưa có giai đoạn đến lịch.");
        var rows = farm.rows("""
                SELECT cs.procedure_stage_id, cs.seq, c.procedure_id, cs.status_code,
                       COALESCE(cs.actual_start_date, GREATEST(cs.planned_start_date, c.start_date,
                           COALESCE(prev.actual_end_date, c.start_date))) AS actual_start_date
                FROM crop_cycle_stages cs JOIN crop_cycles c ON c.id=cs.crop_cycle_id
                LEFT JOIN crop_cycle_stages prev ON prev.crop_cycle_id=c.id AND prev.seq=cs.seq-1
                WHERE cs.id=? AND c.id=? AND cs.id=
                """ + CropSeasonService.CURRENT_STAGE + " FOR UPDATE", f.cycle_stage_id(), cycleId);
        if (rows.isEmpty()) throw ApiException.conflict(null, "Giai đoạn chưa đến lịch, đã đóng hoặc chưa hoàn thành bước trước.");
        var row=rows.getFirst();
        if ("pending".equals(row.get("status_code")))
            farm.update("UPDATE crop_cycle_stages SET status_code='in_progress',actual_start_date=? WHERE id=?",
                    row.get("actual_start_date"), f.cycle_stage_id());
        if ("approved".equals(status)) farm.update("UPDATE crop_cycles SET status_code='growing' WHERE id=?", cycleId);
        Number step=(Number)row.get("procedure_stage_id");
        return new DiaryStage(step==null?null:step.longValue(),((Number)row.get("procedure_id")).longValue(),((Number)row.get("seq")).intValue());
    }

    public long condition(long cycleId, FarmLogRequest f, String email) {
        requireRunning(cycleId);
        require(f.health_note(), "health_note");
        return insert(cycleId, "condition", null, f, null, f.note(), email);
    }

    public long report(long cycleId, FarmLogRequest f, String email) {
        requireRunning(cycleId);
        require(f.note(), "note");
        if (farm.rows("SELECT id FROM crop_cycle_stages WHERE crop_cycle_id=? AND status_code IN ('pending','in_progress') LIMIT 1 FOR UPDATE",cycleId).isEmpty())
            throw ApiException.conflict(null,"Vụ đã hết giai đoạn canh tác, không thể báo sự cố mới.");
        return insert(cycleId, "incident", null, f, "handling", f.note(), email);
    }

    /** Field Staff cập nhật biện pháp, kết quả và trạng thái sự cố. */
    public void handle(long id, FarmLogRequest f, String email) {
        var incident = requireOpen(id);
        require(f.note(), "note");
        String prefix = switch (String.valueOf(f.incident_status_code())) {
            case "handling" -> "[Cập nhật] ";
            case "resolved" -> "[Đã xử lý] ";
            case "unrecoverable" -> "[Không thể khắc phục] ";
            default -> throw ApiException.invalid("incident_status_code","Chọn kết quả xử lý.");
        };
        insert(((Number) incident.get("crop_cycle_id")).longValue(), "incident_action", id, f, null, prefix + f.note().trim(), email);
        farm.update("UPDATE farm_records SET incident_status_code = ? WHERE id = ?", "resolved".equals(f.incident_status_code()) ? "resolved" : "handling", id);
    }

    /** Farm Owner ghi hướng xử lý vào lịch sử. */
    public void comment(long id, FarmLogRequest f, String email) {
        var incident = requireOpen(id);
        require(f.note(), "note");
        insert(((Number) incident.get("crop_cycle_id")).longValue(), "incident_action", id, f, null, "[Hướng xử lý] " + f.note().trim(), email);
    }

    private long insert(long cycleId, String type, Long parent, FarmLogRequest f, String incidentStatus, String note, String email) {
        return insert(cycleId, type, parent, f, incidentStatus, note, email, null);
    }

    private long insert(long cycleId, String type, Long parent, FarmLogRequest f, String incidentStatus, String note, String email, Long stageId) {
        long userId = users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
        String photos = f.photos() == null || f.photos().isEmpty() ? null : json.writeValueAsString(f.photos());
        LocalDateTime at = TimeUtil.nowUtc();
        if ("log".equals(type)) {
            if (f.performed_at() != null && !f.performed_at().isBlank())
                throw ApiException.invalid("performed_at","Nhật ký tự ghi thời gian hiện tại.");
            var repeated = farm.rows("SELECT id FROM farm_records WHERE crop_cycle_id=? AND record_type_code='log' "
                    + "AND recorded_by=? AND cycle_stage_id <=> ? AND note=? AND inputs_used <=> ? AND pest_note <=> ? "
                    + "AND recorded_at BETWEEN ? - INTERVAL 3 SECOND AND ? + INTERVAL 3 SECOND LIMIT 1 FOR UPDATE",
                    cycleId, userId, f.cycle_stage_id(), note.trim(), blank(f.inputs_used()), blank(f.pest_note()), at, at);
            if (!repeated.isEmpty()) throw ApiException.conflict(null, "Nhật ký trùng thời điểm và nội dung, vui lòng kiểm tra.");
        }
        return farm.insert("INSERT INTO farm_records (crop_cycle_id, record_type_code, stage_id, cycle_stage_id, parent_record_id, recorded_by, recorded_at, "
                        + "health_note, soil_moisture, pest_note, environment_note, inputs_used, incident_status_code, note, photos) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                cycleId, type, stageId, "log".equals(type) ? f.cycle_stage_id() : null, parent, userId, at,
                blank(f.health_note()), f.soil_moisture(), blank(f.pest_note()), blank(f.environment_note()), blank(f.inputs_used()),
                incidentStatus, note == null ? "" : note.trim(), photos);
    }

    private String requireRunning(long cycleId) {
        var found = farm.rows("SELECT status_code, start_date > DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR) AS future_start FROM crop_cycles WHERE id = ? AND shop_id = ? FOR UPDATE", cycleId, products.shopId());
        if (found.isEmpty()) throw ApiException.notFound("Không có mùa vụ này.");
        String status = (String) found.get(0).get("status_code");
        if ("1".equals(String.valueOf(found.getFirst().get("future_start"))) || !List.of("approved", "growing", "harvesting").contains(status)) {
            throw ApiException.conflict(null, "Vụ chưa đến ngày trồng, chưa duyệt hoặc đã kết thúc.");
        }
        return status;
    }

    private Map<String, Object> requireIncident(long id) {
        var found = farm.rows(COLUMNS + OWN + "AND r.id = ? AND r.record_type_code = 'incident'", products.shopId(), id);
        if (found.isEmpty()) throw ApiException.notFound("Không có sự cố này.");
        return found.get(0);
    }

    private Map<String, Object> requireOpen(long id) {
        var locked = farm.rows("SELECT r.crop_cycle_id FROM farm_records r JOIN crop_cycles c ON c.id=r.crop_cycle_id "
                + "WHERE r.id=? AND c.shop_id=? AND r.record_type_code='incident' FOR UPDATE", id, products.shopId());
        if (locked.isEmpty()) throw ApiException.notFound("Không có sự cố này.");
        requireRunning(((Number) locked.getFirst().get("crop_cycle_id")).longValue());
        var incident = requireIncident(id);
        if ("resolved".equals(incident.get("incident_status_code"))) throw ApiException.conflict(null, "Sự cố đã xử lý xong.");
        return incident;
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) throw ApiException.invalid(field, "Vui lòng nhập trường này.");
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Map<String, Object> local(Map<String, Object> row) {
        var result = new LinkedHashMap<>(row);
        unpackDiary(result);
        if (row.get("recorded_at") instanceof LocalDateTime utc) result.put("recorded_at", TimeUtil.sangVn(utc));
        return result;
    }
}

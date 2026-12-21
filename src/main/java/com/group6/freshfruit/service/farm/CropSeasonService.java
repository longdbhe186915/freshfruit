package com.group6.freshfruit.service.farm;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.farm.CropSeasonRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.farm.FarmRepository;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.TreeMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Mùa vụ: tạo, sửa, duyệt, tiến độ, hồ sơ.
 * Quy tắc: database KHÔNG có trigger, service tự đặt occupies_greenhouse = 1 khi duyệt; UNIQUE occupy_guard chặn hai mùa vụ cùng nhà kính.
 * Giai đoạn thực tế lấy từ nhật ký, ngày kế hoạch chỉ dùng để đối chiếu.
 */
@Service
@Transactional
public class CropSeasonService {

    private static final int STALE_DAYS = 3;

    private static final String SELECT = "SELECT c.id, c.greenhouse_id, c.variety_id, c.procedure_id, c.area_m2, c.planned_plants, "
            + "CAST(c.start_date AS CHAR) AS start_date, CAST(c.expected_harvest_date AS CHAR) AS expected_harvest_date, c.status_code, "
            + "EXISTS(SELECT 1 FROM crop_cycles other WHERE other.greenhouse_id=c.greenhouse_id AND other.id<>c.id "
            + "AND other.status_code='planned' AND other.start_date<=c.expected_harvest_date AND other.expected_harvest_date>=c.start_date) AS overlaps_plan, "
            + "EXISTS(SELECT 1 FROM farm_records r0 WHERE r0.crop_cycle_id=c.id AND r0.record_type_code='condition' AND r0.note LIKE '[Mất mùa] %') AS lost, "
            + "g.name AS greenhouse_name, v.name AS variety_name, v.harvest_type, v.product_id, pr.name AS product_name, EXISTS(SELECT 1 FROM crop_cycle_stages st WHERE st.crop_cycle_id=c.id AND st.status_code IN ('pending','in_progress')) AS has_open_stage, cs.id AS active_stage_id, cs.harvest_id AS care_harvest_id, " + FarmRepository.STAGE_NAME + " AS active_stage_name, p.name AS procedure_name, p.standards_note, "
            + "r.stage_id, CASE WHEN r.stage_id IS NULL AND r.cycle_stage_id IS NULL THEN r.note END AS diary_text, CAST(DATE(r.recorded_at + INTERVAL 7 HOUR) AS CHAR) AS last_record ";
    // Cùng điều kiện cho danh sách, chi tiết và lần ghi nhật ký đầu tiên. Không ghi DB khi đọc.
    static final String CURRENT_STAGE = """
            (SELECT next_stage.id FROM crop_cycle_stages next_stage
             WHERE next_stage.crop_cycle_id=c.id AND next_stage.status_code IN ('pending','in_progress')
             ORDER BY next_stage.seq LIMIT 1)
            AND c.status_code IN ('approved','growing','harvesting')
            AND c.start_date <= DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR)
            AND (cs.status_code='in_progress' OR cs.planned_start_date <= DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR))
            """;
    private static final String FROM = "FROM crop_cycles c JOIN greenhouses g ON g.id = c.greenhouse_id "
            + "JOIN plant_varieties v ON v.id = c.variety_id JOIN cultivation_procedures p ON p.id = c.procedure_id "
            + "LEFT JOIN products pr ON pr.id=v.product_id AND pr.shop_id=c.shop_id "
            + "LEFT JOIN crop_cycle_stages cs ON cs.id=" + CURRENT_STAGE + " LEFT JOIN procedure_stages s ON s.id=cs.procedure_stage_id "
            + "LEFT JOIN farm_records r ON r.id = (SELECT l.id FROM farm_records l WHERE l.crop_cycle_id = c.id "
            + "AND l.record_type_code = 'log' "
            + "AND l.recorded_at >= c.start_date - INTERVAL 7 HOUR AND l.recorded_at <= UTC_TIMESTAMP(3) "
            + "ORDER BY l.recorded_at DESC, l.id DESC LIMIT 1) WHERE c.shop_id = ? ";

    private final FarmRepository farm;
    private final ProductRepository products;
    private final UserRepository users;
    private final ObjectMapper json;

    CropSeasonService(FarmRepository farm, ProductRepository products, UserRepository users, ObjectMapper json) {
        this.farm = farm;
        this.products = products;
        this.users = users;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> page(int page, int size, String keyword) {
        int limit = Math.min(Math.max(size, 1), 100);
        int offset = (Math.min(Math.max(page, 1), 100_000) - 1) * limit;
        String q = keyword.trim();
        String filter = "AND (? = '' OR LOCATE(?, g.name) > 0 OR LOCATE(?, v.name) > 0 OR CAST(c.id AS CHAR) = ?) ";
        long shop = products.shopId();
        LocalDate today = LocalDate.now(TimeUtil.VN);
        var procedures = new HashMap<Object, List<Map<String, Object>>>();
        var data = farm.rows(SELECT + FROM + filter + "ORDER BY c.id DESC LIMIT ? OFFSET ?", shop, q, q, q, q, limit, offset)
                .stream().map(row -> withProgress(row, procedures.computeIfAbsent(row.get("procedure_id"), this::stages), today)).toList();
        long total = ((Number) farm.rows("SELECT COUNT(*) AS n " + FROM + filter, shop, q, q, q, q).get(0).get("n")).longValue();
        return Map.of("data", data, "meta", Map.of("tong", total));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long id) {
        var found = farm.rows(SELECT + FROM + "AND c.id = ?", products.shopId(), id);
        if (found.isEmpty()) throw ApiException.notFound("Không có mùa vụ này.");
        var row = found.get(0);
        var result = withProgress(row, stages(row.get("procedure_id")), LocalDate.now(TimeUtil.VN));
        var records = farm.rows("SELECT r.id, r.cycle_stage_id, r.stage_id, r.record_type_code, r.recorded_at, r.created_at, r.health_note, r.soil_moisture, r.pest_note, r.environment_note, "
                + "r.inputs_used, r.incident_status_code, r.note, r.photos, " + FarmRepository.STAGE_NAME + " AS stage_name "
                + "FROM farm_records r LEFT JOIN procedure_stages s ON s.id = r.stage_id LEFT JOIN crop_cycle_stages cs ON cs.id=r.cycle_stage_id WHERE r.crop_cycle_id = ? ORDER BY r.recorded_at DESC, r.id DESC", id);
        var harvests = farm.rows("SELECT h.harvested_on AS recorded_at, h.quantity_kg, h.photos, l.lot_code, l.accepted_kg "
                + "FROM harvests h JOIN lots l ON l.id = h.lot_id WHERE h.crop_cycle_id = ? ORDER BY h.harvested_on, h.id", id);
        var cycleStages = farm.rows("""
                SELECT cs.*, %s AS name, s.watering_guide, s.fertilizing_guide, s.pest_guide, s.environment_guide,
                  (SELECT COUNT(*) FROM farm_records r WHERE r.cycle_stage_id=cs.id AND r.record_type_code='log') AS log_count,
                  EXISTS(SELECT 1 FROM farm_records r WHERE r.cycle_stage_id=cs.id AND JSON_LENGTH(r.photos)>0) AS has_photo
                FROM crop_cycle_stages cs LEFT JOIN procedure_stages s ON s.id=cs.procedure_stage_id
                WHERE cs.crop_cycle_id=? ORDER BY cs.seq
                """.formatted(FarmRepository.STAGE_NAME), id);
        for (var stage : cycleStages) {
            if (stage.get("id").equals(row.get("active_stage_id"))) stage.put("status_code", "in_progress");
        }
        result.put("cycle_stages", cycleStages);
        result.put("harvests", harvests.stream().map(this::withPhotos).toList());
        result.put("records", records.stream().map(this::withPhotos).toList());
        var proposals = farm.rows("SELECT d.note, CASE WHEN EXISTS(SELECT 1 FROM harvests h WHERE h.proposal_id=d.id) "
                + "THEN 'harvested' ELSE COALESCE(d.decision_code,'pending') END AS proposal_status "
                + "FROM harvest_proposals d WHERE d.crop_cycle_id=? ORDER BY d.proposed_at DESC,d.id DESC LIMIT 1", id);
        result.put("proposal_status", proposals.isEmpty() ? null : proposals.getFirst().get("proposal_status"));
        result.put("proposal_note", proposals.isEmpty() ? null : proposals.get(0).get("note"));
        return result;
    }

    /** Cùng transaction, khóa theo ID để hai yêu cầu chọn ngược thứ tự không chờ lẫn nhau. */
    public List<Long> createMany(List<CropSeasonRequest> plans) {
        var ordered = new TreeMap<Long, CropSeasonRequest>();
        for (var plan : plans) {
            if (ordered.put(plan.greenhouse_id(), plan) != null) {
                throw ApiException.invalid("plans", "Mỗi nhà kính chỉ được chọn một lần.");
            }
        }
        var ids = new HashMap<Long, Long>();
        ordered.forEach((id, plan) -> {
            try {
                ids.put(id, create(plan));
            } catch (ApiException error) {
                String message = "Nhà kính #" + id + " · " + error.getMessage();
                throw switch (error.status()) {
                    case CONFLICT -> ApiException.conflict(error.field(), message);
                    case BAD_REQUEST -> ApiException.invalid(error.field(), message);
                    default -> error;
                };
            }
        });
        return plans.stream().map(plan -> ids.get(plan.greenhouse_id())).toList();
    }

    public long create(CropSeasonRequest f) {
        var size = check(f);
        long id = farm.insert("INSERT INTO crop_cycles (shop_id, greenhouse_id, variety_id, procedure_id, area_m2, planned_plants, "
                        + "start_date, expected_harvest_date, status_code, occupies_greenhouse) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'planned', 0)",
                products.shopId(), f.greenhouse_id(), f.variety_id(), f.procedure_id(), size.area(), size.plants(),
                f.start_date(), f.expected_harvest_date());
        schedule(id, f);
        return id;
    }

    /** Chỉ sửa được kế hoạch chưa duyệt. */
    public void update(long id, CropSeasonRequest f) {
        requirePlanned(id);
        var size = check(f);
        farm.update("UPDATE crop_cycles SET greenhouse_id = ?, variety_id = ?, procedure_id = ?, area_m2 = ?, planned_plants = ?, "
                        + "start_date = ?, expected_harvest_date = ? WHERE id = ?",
                f.greenhouse_id(), f.variety_id(), f.procedure_id(), size.area(), size.plants(),
                f.start_date(), f.expected_harvest_date(), id);
        farm.update("DELETE FROM crop_cycle_stages WHERE crop_cycle_id=? AND status_code='pending'", id);
        schedule(id, f);
    }

    private void schedule(long id, CropSeasonRequest f) {
        var steps = stages(f.procedure_id());
        long days = ChronoUnit.DAYS.between(f.start_date(), f.expected_harvest_date()) + 1;
        if (steps.isEmpty() || steps.size() > days) {
            throw ApiException.invalid("procedure_id", "Cần ít nhất một ngày cho mỗi giai đoạn.");
        }
        long total = steps.stream().mapToLong(r -> ((Number) r.get("expected_days")).longValue()).sum();
        long elapsed = 0, start = 0;
        int seq = 0;
        for (var step : steps) {
            elapsed += ((Number) step.get("expected_days")).longValue();
            seq++;
            long next = Math.clamp(Math.round((double) elapsed * days / total), start + 1, days - steps.size() + seq);
            farm.update("INSERT INTO crop_cycle_stages (crop_cycle_id,procedure_stage_id,seq,planned_start_date,planned_end_date) VALUES (?,?,?,?,?)",
                    id, step.get("id"), seq, f.start_date().plusDays(start), f.start_date().plusDays(next - 1));
            start = next;
        }
    }

    public void approveMany(List<Long> ids, String email) {
        ids.stream().sorted().forEach(id -> approve(id, email));
    }

    public void approve(long id, String email) {
        var plan = requirePlanned(id);
        requireCurrentStart(LocalDate.parse(plan.get("start_date").toString()));
        long greenhouse = ((Number) plan.get("greenhouse_id")).longValue();
        var house = requireFree(greenhouse);
        if (!farm.exists("SELECT COUNT(*) FROM crop_cycles c JOIN plant_varieties v ON v.id=c.variety_id "
                + "JOIN cultivation_procedures p ON p.id=c.procedure_id JOIN products pr ON pr.id=v.product_id AND pr.shop_id=c.shop_id WHERE c.id=? AND v.is_active=1 "
                + "AND p.status_code='active' AND c.area_m2=?", id, house.get("area_m2"))) {
            throw ApiException.conflict(null, "Kiểm tra lại giống, quy trình và diện tích trước khi duyệt.");
        }
        long userId = users.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
        farm.update("UPDATE crop_cycles SET status_code = 'approved', occupies_greenhouse = 1, approved_by = ?, approved_at = ? WHERE id = ?",
                userId, TimeUtil.nowUtc(), id);
    }

    private Map<String, Object> requirePlanned(long id) {
        var found = farm.rows("SELECT greenhouse_id, status_code, start_date FROM crop_cycles WHERE id = ? AND shop_id = ? FOR UPDATE", id, products.shopId());
        if (found.isEmpty()) throw ApiException.notFound("Không có mùa vụ này.");
        if (!"planned".equals(found.get(0).get("status_code"))) {
            throw ApiException.conflict(null, "Chỉ kế hoạch chờ duyệt mới thao tác được.");
        }
        return found.get(0);
    }

    /** Khóa dòng nhà kính để hai người không chiếm cùng lúc. */
    private Map<String, Object> requireFree(long greenhouseId) {
        var found = farm.rows("SELECT area_m2, status_code FROM greenhouses WHERE id = ? AND shop_id = ? FOR UPDATE", greenhouseId, products.shopId());
        if (found.isEmpty()) throw ApiException.invalid("greenhouse_id", "Nhà kính không tồn tại.");
        if (!"active".equals(found.get(0).get("status_code"))) {
            throw ApiException.conflict("greenhouse_id", "Nhà kính đang không hoạt động.");
        }
        if (farm.exists("SELECT COUNT(*) FROM crop_cycles WHERE greenhouse_id = ? AND occupies_greenhouse = 1", greenhouseId)) {
            throw ApiException.conflict("greenhouse_id", "Nhà kính đang có mùa vụ khác.");
        }
        return found.get(0);
    }

    private record Size(BigDecimal area, int plants) {}

    static int plantCount(BigDecimal area, BigDecimal density) {
        BigDecimal count = area.multiply(density).setScale(0, java.math.RoundingMode.DOWN);
        if (count.signum() <= 0 || count.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            throw ApiException.invalid("variety_id", "Mật độ và diện tích không cho số cây hợp lệ.");
        }
        return count.intValueExact();
    }

    static void requireCurrentStart(LocalDate start) {
        if (start.isBefore(LocalDate.now(TimeUtil.VN)))
            throw ApiException.invalid("start_date", "Ngày bắt đầu đã qua. Chọn lại từ hôm nay trước khi lưu hoặc duyệt.");
    }

    private Size check(CropSeasonRequest f) {
        requireCurrentStart(f.start_date());
        if (!f.expected_harvest_date().isAfter(f.start_date())) {
            throw ApiException.invalid("expected_harvest_date", "Ngày thu dự kiến phải sau ngày bắt đầu.");
        }
        var greenhouse = requireFree(f.greenhouse_id());
        var matches = farm.rows("SELECT v.density FROM plant_varieties v "
                + "JOIN cultivation_procedures p ON ((p.id=v.default_procedure_id AND p.procedure_type='initial') OR (v.harvest_type='multiple' AND p.id=v.aftercare_procedure_id AND p.procedure_type='aftercare')) "
                + "JOIN products pr ON pr.id=v.product_id AND pr.shop_id=? "
                + "WHERE v.id = ? AND p.id = ? AND v.is_active = 1 AND v.harvest_type IS NOT NULL AND p.status_code = 'active' FOR UPDATE",
                products.shopId(), f.variety_id(), f.procedure_id());
        if (matches.isEmpty()) throw ApiException.invalid("procedure_id", "Chọn quy trình đã gắn với giống đã đủ thông tin.");
        if (matches.getFirst().get("density") == null) {
            throw ApiException.invalid("variety_id", "Hãy bổ sung mật độ cây trong phần Giống cây.");
        }
        var area = (BigDecimal) greenhouse.get("area_m2");
        return new Size(area, plantCount(area, new BigDecimal(matches.getFirst().get("density").toString())));
    }

    private List<Map<String, Object>> stages(Object procedureId) {
        return farm.rows("SELECT id, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide FROM procedure_stages WHERE procedure_id = ? ORDER BY seq", procedureId);
    }

    static Map<String, Object> withProgress(Map<String, Object> row, List<Map<String, Object>> stages, LocalDate today) {
        var result = new LinkedHashMap<>(row);
        String manual = FarmLogService.manualStage(result.remove("diary_text"));
        if (manual != null) result.put("stage_name", manual);
        LocalDate start = LocalDate.parse((String) row.get("start_date"));
        LocalDate end = LocalDate.parse((String) row.get("expected_harvest_date"));
        String status = (String) row.get("status_code");
        if (("harvesting".equals(status) && row.get("care_harvest_id") != null)
                || ("approved".equals(status) && row.get("active_stage_id") != null))
            result.put("status_code", "growing");
        long plan = Math.max(1, ChronoUnit.DAYS.between(start, end) + 1);
        long total = stages.stream().mapToLong(s -> ((Number) s.get("expected_days")).longValue()).sum();
        long elapsed = 0;
        long offset = 0;
        int actual = -1, expected = -1;
        var timeline = new java.util.ArrayList<Map<String, Object>>();
        for (int i = 0; i < stages.size() && total > 0; i++) {
            var stage = new LinkedHashMap<>(stages.get(i));
            LocalDate from = start.plusDays(offset);
            elapsed += ((Number) stage.get("expected_days")).longValue();
            offset = Math.clamp(Math.round((double) elapsed * plan / total), offset + 1, Math.max(offset + 1, plan - stages.size() + i + 1));
            LocalDate until = start.plusDays(offset);
            stage.put("from", from);
            stage.put("to", until.isAfter(from) ? until.minusDays(1) : from);
            timeline.add(stage);
            if (!today.isBefore(from) && today.isBefore(until)) {
                expected = i;
                result.put("expected_stage", stage.get("name"));
            }
            if (stage.get("id").equals(row.get("stage_id")) || stage.get("name").equals(manual)) {
                actual = i;
                result.put("stage_name", stage.get("name"));
            }
        }
        result.put("stages", timeline);
        String last = (String) row.get("last_record");
        String health;
        if (!List.of("approved", "growing", "harvesting").contains(status)) health = null;
        else if (today.isBefore(start)) health = "upcoming";
        else if ("harvesting".equals(status) || row.get("care_harvest_id") != null) health = null;
        else if (today.isAfter(end)) health = "late";
        else if (last == null || actual < 0 || expected < 0) health = "unknown";
        else if (ChronoUnit.DAYS.between(LocalDate.parse(last), today) >= STALE_DAYS) health = "stale";
        else if (actual == expected) health = "ok";
        else health = actual > expected ? "early" : "behind";
        result.put("progress_status", health);
        return result;
    }

    /** Cột photos là JSON (mảng URL). */
    private Map<String, Object> withPhotos(Map<String, Object> row) {
        var result = new LinkedHashMap<>(row);
        if (row.get("created_at") instanceof java.time.LocalDateTime created) result.put("created_at", TimeUtil.sangVn(created));
        FarmLogService.unpackDiary(result);
        Object photos = row.get("photos");
        result.put("photos", photos == null ? List.of() : json.readValue(photos.toString(), List.class));
        if (row.get("recorded_at") instanceof java.time.LocalDateTime utc) result.put("recorded_at", TimeUtil.sangVn(utc));
        return result;
    }
}

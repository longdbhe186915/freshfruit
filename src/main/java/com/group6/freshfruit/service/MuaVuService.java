package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.MuaVuRequest;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.TrangTraiRepository;
import com.group6.freshfruit.util.ThoiGian;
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
public class MuaVuService {

    private static final int STALE_DAYS = 3;

    private static final String SELECT = "SELECT c.id, c.greenhouse_id, c.variety_id, c.procedure_id, c.area_m2, c.planned_plants, "
            + "CAST(c.start_date AS CHAR) AS start_date, CAST(c.expected_harvest_date AS CHAR) AS expected_harvest_date, c.status_code, "
            + "EXISTS(SELECT 1 FROM crop_cycles other WHERE other.greenhouse_id=c.greenhouse_id AND other.id<>c.id "
            + "AND other.status_code='planned' AND other.start_date<=c.expected_harvest_date AND other.expected_harvest_date>=c.start_date) AS overlaps_plan, "
            + "EXISTS(SELECT 1 FROM farm_records r0 WHERE r0.crop_cycle_id=c.id AND r0.record_type_code='condition' AND r0.note LIKE '[Mất mùa] %') AS lost, "
            + "src.value_text AS seed_source, g.name AS greenhouse_name, v.name AS variety_name, p.name AS procedure_name, p.standards_note, "
            + "r.stage_id, CAST(DATE(r.recorded_at + INTERVAL 7 HOUR) AS CHAR) AS last_record ";
    private static final String FROM = "FROM crop_cycles c JOIN greenhouses g ON g.id = c.greenhouse_id "
            + "JOIN plant_varieties v ON v.id = c.variety_id JOIN cultivation_procedures p ON p.id = c.procedure_id "
            + "LEFT JOIN app_settings src ON src.shop_id = c.shop_id AND src.setting_key = CONCAT('farm_cycle_seed_',c.id) "
            + "LEFT JOIN farm_records r ON r.id = (SELECT l.id FROM farm_records l WHERE l.crop_cycle_id = c.id "
            + "AND l.record_type_code = 'log' AND l.stage_id IS NOT NULL "
            + "AND l.recorded_at >= c.start_date - INTERVAL 7 HOUR AND l.recorded_at <= UTC_TIMESTAMP(3) "
            + "ORDER BY l.recorded_at DESC, l.id DESC LIMIT 1) WHERE c.shop_id = ? ";

    private final TrangTraiRepository farm;
    private final SanPhamRepository products;
    private final NguoiDungRepository users;
    private final ObjectMapper json;

    MuaVuService(TrangTraiRepository farm, SanPhamRepository products, NguoiDungRepository users, ObjectMapper json) {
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
        LocalDate today = LocalDate.now(ThoiGian.VN);
        var procedures = new HashMap<Object, List<Map<String, Object>>>();
        var data = farm.rows(SELECT + FROM + filter + "ORDER BY c.id DESC LIMIT ? OFFSET ?", shop, q, q, q, q, limit, offset)
                .stream().map(row -> withProgress(row, procedures.computeIfAbsent(row.get("procedure_id"), this::stages), today)).toList();
        long total = ((Number) farm.rows("SELECT COUNT(*) AS n " + FROM + filter, shop, q, q, q, q).get(0).get("n")).longValue();
        return Map.of("data", data, "meta", Map.of("tong", total));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long id) {
        var found = farm.rows(SELECT + FROM + "AND c.id = ?", products.shopId(), id);
        if (found.isEmpty()) throw LoiApiException.notFound("Không có mùa vụ này.");
        var row = found.get(0);
        var result = withProgress(row, stages(row.get("procedure_id")), LocalDate.now(ThoiGian.VN));
        var records = farm.rows("SELECT r.id, r.stage_id, r.record_type_code, r.recorded_at, r.created_at, r.health_note, r.soil_moisture, r.pest_note, r.environment_note, "
                + "r.inputs_used, r.incident_status_code, r.note, r.photos, s.name AS stage_name "
                + "FROM farm_records r LEFT JOIN procedure_stages s ON s.id = r.stage_id WHERE r.crop_cycle_id = ? ORDER BY r.recorded_at DESC, r.id DESC", id);
        var harvests = farm.rows("SELECT h.harvested_on AS recorded_at, h.quantity_kg, h.photos, l.lot_code, l.accepted_kg "
                + "FROM harvests h JOIN lots l ON l.id = h.lot_id WHERE h.crop_cycle_id = ? ORDER BY h.harvested_on, h.id", id);
        result.put("harvests", harvests.stream().map(this::withPhotos).toList());
        result.put("care_activities", GhiNhanService.ACTIVITIES);
        result.put("records", records.stream().map(this::withPhotos).toList());
        var proposals = farm.rows("SELECT note FROM harvest_proposals WHERE crop_cycle_id = ? ORDER BY proposed_at DESC LIMIT 1", id);
        result.put("proposal_note", proposals.isEmpty() ? null : proposals.get(0).get("note"));
        return result;
    }

    /** Cùng transaction, khóa theo ID để hai yêu cầu chọn ngược thứ tự không chờ lẫn nhau. */
    public List<Long> createMany(List<MuaVuRequest> plans) {
        var ordered = new TreeMap<Long, MuaVuRequest>();
        for (var plan : plans) {
            if (ordered.put(plan.greenhouse_id(), plan) != null) {
                throw LoiApiException.invalid("plans", "Mỗi nhà kính chỉ được chọn một lần.");
            }
        }
        var ids = new HashMap<Long, Long>();
        ordered.forEach((id, plan) -> {
            try {
                ids.put(id, create(plan));
            } catch (LoiApiException error) {
                String message = "Nhà kính #" + id + " · " + error.getMessage();
                throw switch (error.status()) {
                    case CONFLICT -> LoiApiException.conflict(error.field(), message);
                    case BAD_REQUEST -> LoiApiException.invalid(error.field(), message);
                    default -> error;
                };
            }
        });
        return plans.stream().map(plan -> ids.get(plan.greenhouse_id())).toList();
    }

    public long create(MuaVuRequest f) {
        var size = check(f);
        long id = farm.insert("INSERT INTO crop_cycles (shop_id, greenhouse_id, variety_id, procedure_id, area_m2, planned_plants, "
                        + "start_date, expected_harvest_date, status_code, occupies_greenhouse) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'planned', 0)",
                products.shopId(), f.greenhouse_id(), f.variety_id(), f.procedure_id(), size.area(), size.plants(),
                f.start_date(), f.expected_harvest_date());
        saveSource(id, f);
        return id;
    }

    /** Chỉ sửa được kế hoạch chưa duyệt. */
    public void update(long id, MuaVuRequest f) {
        requirePlanned(id);
        var size = check(f);
        farm.update("UPDATE crop_cycles SET greenhouse_id = ?, variety_id = ?, procedure_id = ?, area_m2 = ?, planned_plants = ?, "
                        + "start_date = ?, expected_harvest_date = ? WHERE id = ?",
                f.greenhouse_id(), f.variety_id(), f.procedure_id(), size.area(), size.plants(),
                f.start_date(), f.expected_harvest_date(), id);
        saveSource(id, f);
    }

    private void saveSource(long id, MuaVuRequest f) {
        var source = f.seed_source();
        if (source == null || source.received_on() != null) {
            throw LoiApiException.invalid("seed_source", "Nhập nguồn giống của vụ này, không cần ngày nhận.");
        }
        TrangTraiService.saveSource(farm, products.shopId(), "farm_cycle_seed_" + id, source);
    }

    public void approveMany(List<Long> ids, String email) {
        ids.stream().sorted().forEach(id -> approve(id, email));
    }

    public void approve(long id, String email) {
        long greenhouse = ((Number) requirePlanned(id).get("greenhouse_id")).longValue();
        var house = requireFree(greenhouse);
        if (!farm.exists("SELECT COUNT(*) FROM crop_cycles c JOIN plant_varieties v ON v.id=c.variety_id "
                + "JOIN cultivation_procedures p ON p.id=c.procedure_id JOIN app_settings a ON a.shop_id=c.shop_id "
                + "AND a.setting_key=CONCAT('farm_cycle_seed_',c.id) WHERE c.id=? AND v.is_active=1 "
                + "AND p.status_code='active' AND c.area_m2=?", id, house.get("area_m2"))) {
            throw LoiApiException.conflict(null, "Kiểm tra lại nguồn giống, giống, quy trình và diện tích trước khi duyệt.");
        }
        long userId = users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
        farm.update("UPDATE crop_cycles SET status_code = 'approved', occupies_greenhouse = 1, approved_by = ?, approved_at = ? WHERE id = ?",
                userId, ThoiGian.nowUtc(), id);
    }

    private Map<String, Object> requirePlanned(long id) {
        var found = farm.rows("SELECT greenhouse_id, status_code FROM crop_cycles WHERE id = ? AND shop_id = ? FOR UPDATE", id, products.shopId());
        if (found.isEmpty()) throw LoiApiException.notFound("Không có mùa vụ này.");
        if (!"planned".equals(found.get(0).get("status_code"))) {
            throw LoiApiException.conflict(null, "Chỉ kế hoạch chờ duyệt mới thao tác được.");
        }
        return found.get(0);
    }

    /** Khóa dòng nhà kính để hai người không chiếm cùng lúc. */
    private Map<String, Object> requireFree(long greenhouseId) {
        var found = farm.rows("SELECT area_m2, status_code FROM greenhouses WHERE id = ? AND shop_id = ? FOR UPDATE", greenhouseId, products.shopId());
        if (found.isEmpty()) throw LoiApiException.invalid("greenhouse_id", "Nhà kính không tồn tại.");
        if (!"active".equals(found.get(0).get("status_code"))) {
            throw LoiApiException.conflict("greenhouse_id", "Nhà kính đang không hoạt động.");
        }
        if (farm.exists("SELECT COUNT(*) FROM crop_cycles WHERE greenhouse_id = ? AND occupies_greenhouse = 1", greenhouseId)) {
            throw LoiApiException.conflict("greenhouse_id", "Nhà kính đang có mùa vụ khác.");
        }
        return found.get(0);
    }

    private record Size(BigDecimal area, int plants) {}

    static int plantCount(BigDecimal area, BigDecimal density) {
        BigDecimal count = area.multiply(density).setScale(0, java.math.RoundingMode.DOWN);
        if (count.signum() <= 0 || count.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            throw LoiApiException.invalid("variety_id", "Mật độ và diện tích không cho số cây hợp lệ.");
        }
        return count.intValueExact();
    }

    private Size check(MuaVuRequest f) {
        if (!f.expected_harvest_date().isAfter(f.start_date())) {
            throw LoiApiException.invalid("expected_harvest_date", "Ngày thu dự kiến phải sau ngày bắt đầu.");
        }
        var greenhouse = requireFree(f.greenhouse_id());
        var matches = farm.rows("SELECT a.value_text AS density FROM plant_varieties v "
                + "JOIN cultivation_procedures p ON p.plant_type_id = v.plant_type_id "
                + "LEFT JOIN app_settings a ON a.setting_key = CONCAT('farm_density_', v.id) AND a.shop_id = ? "
                + "WHERE v.id = ? AND p.id = ? AND v.is_active = 1 AND p.status_code = 'active' FOR UPDATE",
                products.shopId(), f.variety_id(), f.procedure_id());
        if (matches.isEmpty()) throw LoiApiException.invalid("procedure_id", "Giống cây và quy trình phải đang dùng và cùng loại cây.");
        if (matches.getFirst().get("density") == null) {
            throw LoiApiException.invalid("variety_id", "Hãy bổ sung mật độ cây trong phần Giống cây.");
        }
        var area = (BigDecimal) greenhouse.get("area_m2");
        return new Size(area, plantCount(area, new BigDecimal(matches.getFirst().get("density").toString())));
    }

    private List<Map<String, Object>> stages(Object procedureId) {
        return farm.rows("SELECT id, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide FROM procedure_stages WHERE procedure_id = ? ORDER BY seq", procedureId);
    }

    static Map<String, Object> withProgress(Map<String, Object> row, List<Map<String, Object>> stages, LocalDate today) {
        var result = new LinkedHashMap<>(TrangTraiService.withSource(row));
        LocalDate start = LocalDate.parse((String) row.get("start_date"));
        LocalDate end = LocalDate.parse((String) row.get("expected_harvest_date"));
        String status = (String) row.get("status_code");
        long plan = Math.max(1, ChronoUnit.DAYS.between(start, end));
        long total = stages.stream().mapToLong(s -> ((Number) s.get("expected_days")).longValue()).sum();
        long elapsed = 0;
        int actual = -1, expected = -1;
        var timeline = new java.util.ArrayList<Map<String, Object>>();
        for (int i = 0; i < stages.size() && total > 0; i++) {
            var stage = new LinkedHashMap<>(stages.get(i));
            LocalDate from = start.plusDays(Math.round((double) elapsed * plan / total));
            elapsed += ((Number) stage.get("expected_days")).longValue();
            LocalDate until = i == stages.size() - 1 ? end.plusDays(1)
                    : start.plusDays(Math.round((double) elapsed * plan / total));
            stage.put("from", from);
            stage.put("to", until.isAfter(from) ? until.minusDays(1) : from);
            timeline.add(stage);
            if (!today.isBefore(from) && today.isBefore(until)) {
                expected = i;
                result.put("expected_stage", stage.get("name"));
            }
            if (stage.get("id").equals(row.get("stage_id"))) {
                actual = i;
                result.put("stage_name", stage.get("name"));
            }
        }
        result.put("stages", timeline);
        String last = (String) row.get("last_record");
        String health;
        if (!List.of("approved", "growing", "harvesting").contains(status)) health = null;
        else if (today.isBefore(start)) health = "upcoming";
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
        if (row.get("created_at") instanceof java.time.LocalDateTime created) result.put("created_at", ThoiGian.sangVn(created));
        Object photos = row.get("photos");
        result.put("photos", photos == null ? List.of() : json.readValue(photos.toString(), List.class));
        if (row.get("recorded_at") instanceof java.time.LocalDateTime utc) result.put("recorded_at", ThoiGian.sangVn(utc));
        return result;
    }
}

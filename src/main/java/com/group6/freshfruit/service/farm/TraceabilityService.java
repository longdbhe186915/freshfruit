package com.group6.freshfruit.service.farm;

import com.group6.freshfruit.repository.farm.FarmRepository;
import com.group6.freshfruit.util.DocumentCode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import tools.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TraceabilityService {
    private final FarmRepository farm;

    private final ObjectMapper json;

    public TraceabilityService(FarmRepository farm, ObjectMapper json) {
        this.json = json;
        this.farm = farm;
    }

    @Transactional(readOnly = true)
    public Optional<Map<String, Object>> find(String code) {
        return lookup(code, false);
    }

    @Transactional(readOnly = true)
    public Optional<Map<String, Object>> preview(String code) {
        return lookup(code, true);
    }

    private Optional<Map<String, Object>> lookup(String code, boolean preview) {
        var rows = farm.rows("""
                SELECT h.id AS harvest_id, l.id AS lot_id, l.status_code, h.created_at AS harvested_at, l.shop_id, h.photos AS harvest_photos,
                       (SELECT DATE(MIN(b.received_at) + INTERVAL 7 HOUR) FROM handovers b WHERE b.harvest_id = h.id AND b.received_kg > 0) AS received,
                       l.lot_code, p.name AS product_name, l.harvested_on, l.expires_on, g.code AS greenhouse_code,
                       v.name AS variety_name, c.id AS cycle_id, c.start_date, a.value_text AS fields,
                       (SELECT MIN(b.handed_at) FROM handovers b WHERE b.harvest_id = h.id AND b.received_kg > 0) AS handed
                FROM lots l JOIN harvests h ON h.lot_id = l.id JOIN crop_cycles c ON c.id = h.crop_cycle_id
                JOIN greenhouses g ON g.id = c.greenhouse_id JOIN plant_varieties v ON v.id = c.variety_id
                JOIN products p ON p.id = l.product_id
                JOIN app_settings a ON a.shop_id = l.shop_id AND a.setting_key = 'public_trace_fields'
                WHERE l.qr_code = ? AND (l.is_public_trace = 1 OR ? = 1) AND l.accepted_kg > 0
                  AND l.status_code IN ('passed','depleted','locked')
                """, code, preview ? 1 : 0);
        if (rows.isEmpty() || rows.getFirst().get("handed") == null) return Optional.empty();
        var lot = rows.getFirst();
        if ("locked".equals(lot.get("status_code")) || LocalDate.parse(lot.get("expires_on").toString()).isBefore(DocumentCode.homNay())) {
            return Optional.of(Map.of("notice", "locked".equals(lot.get("status_code"))
                    ? "Lô đang bị khóa. Vui lòng liên hệ cửa hàng." : "Lô đã hết hạn. Vui lòng liên hệ cửa hàng."));
        }
        var allowed = Arrays.stream(String.valueOf(lot.get("fields")).split(",")).map(String::trim).toList();
        var result = new LinkedHashMap<String, Object>();
        for (String key : List.of("lot_code", "product_name", "harvested_on", "expires_on", "greenhouse_code", "variety_name")) {
            if (allowed.contains(key)) result.put(key, lot.get(key));
        }
        for (String key : List.of("harvested_on", "expires_on")) {
            result.computeIfPresent(key, (k, value) -> LocalDate.parse(value.toString()));
        }
        var selected = approved(farm, ((Number) lot.get("shop_id")).longValue(), ((Number) lot.get("lot_id")).longValue());
        result.put("harvest_photos", urls(json, lot.get("harvest_photos")).stream().filter(selected::contains).toList());
        result.put("received", LocalDate.parse(lot.get("received").toString()));
        var records = farm.rows("""
                SELECT DATE(r.recorded_at + INTERVAL 7 HOUR) AS log_day, %s AS stage, r.photos, r.cycle_stage_id, r.note AS description, CASE WHEN r.stage_id IS NULL THEN r.note END AS diary_text,
                       SUBSTRING_INDEX(r.note, CHAR(10), 1) AS first_line
                FROM farm_records r LEFT JOIN procedure_stages s ON s.id = r.stage_id
                LEFT JOIN crop_cycle_stages cs ON cs.id=r.cycle_stage_id
                WHERE (cs.harvest_id IS NULL OR cs.harvest_id < ?) AND r.crop_cycle_id = ? AND r.record_type_code = 'log' AND r.recorded_at <= LEAST(?, ?) AND r.created_at <= ?
                  AND DATE(r.recorded_at + INTERVAL 7 HOUR) BETWEEN ? AND ?
                ORDER BY r.recorded_at, r.id
                """.formatted(FarmRepository.STAGE_NAME), lot.get("harvest_id"), lot.get("cycle_id"), lot.get("handed"), lot.get("harvested_at"), lot.get("harvested_at"), lot.get("start_date"), lot.get("harvested_on"));
        result.put("journal", records.stream().map(row -> {
            var log = new LinkedHashMap<>(publicLog(row));
            var photos = urls(json, row.get("photos"));
            log.put("photos", row.get("cycle_stage_id") != null || FarmLogService.manualStage(row.get("diary_text")) != null
                    ? photos : photos.stream().filter(selected::contains).toList());
            return log;
        }).toList());
        return Optional.of(result);
    }

    static List<String> urls(ObjectMapper mapper, Object value) {
        if (value == null) return List.of();
        return Arrays.stream(mapper.readValue(value.toString(), String[].class))
                .filter(s -> s != null && s.matches("/uploads/[a-zA-Z0-9_-]{1,50}[.](jpg|jpeg|png|webp)")).toList();
    }

    static Set<String> approved(FarmRepository farm, long shop, long lot) {
        String prefix = "farm_photo_" + lot + "_";
        return farm.rows("SELECT value_text FROM app_settings WHERE shop_id = ? AND LEFT(setting_key, ?) = ?", shop, prefix.length(), prefix)
                .stream().map(row -> row.get("value_text").toString()).collect(java.util.stream.Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> deliveries(String code, String email) {
        var rows = farm.rows("""
                SELECT o.order_no, s.status_code, s.handed_over_at, a.ended_at, a.proof_photos
                FROM orders o JOIN users u ON u.id = o.user_id JOIN shipments s ON s.order_id = o.id
                LEFT JOIN delivery_attempts a ON a.shipment_id = s.id AND a.result_code = 'success'
                WHERE u.email = ? AND EXISTS (SELECT 1 FROM stock_documents d
                    JOIN stock_document_lines line ON line.document_id = d.id JOIN lots l ON l.id = line.lot_id
                    WHERE d.order_id = o.id AND d.doc_type_code = 'issue' AND l.qr_code = ? AND l.is_public_trace = 1)
                ORDER BY o.id DESC
                """, email, code);
        return rows.stream().map(row -> {
            var delivery = new LinkedHashMap<String, Object>();
            delivery.put("order_no", row.get("order_no"));
            delivery.put("dispatched", row.get("handed_over_at") != null);
            delivery.put("delivered", row.get("ended_at") != null);
            delivery.put("photos", urls(json, row.get("proof_photos")));
            return (Map<String, Object>) delivery;
        }).toList();
    }

    // Nhật ký cũ chỉ công khai các hoạt động đã chọn.
    static Map<String, Object> publicLog(Map<String, Object> row) {
        if (row.get("cycle_stage_id") != null) {
            return Map.of("day", LocalDate.parse(row.get("log_day").toString()), "stage", row.get("stage"),
                    "cycle_stage_id", row.get("cycle_stage_id"), "activities", row.get("description"));
        }
        String stage = FarmLogService.manualStage(row.get("diary_text"));
        if (stage != null) {
            String text = row.get("diary_text").toString();
            return Map.of("day", LocalDate.parse(row.get("log_day").toString()), "stage", stage,
                    "activities", text.substring(text.indexOf('\n') + 1));
        }
        String line = String.valueOf(row.get("first_line"));
        String prefix = "[Chăm sóc] ";
        var actions = line.startsWith(prefix) ? Arrays.stream(line.substring(prefix.length()).split(", "))
                .filter(FarmLogService.ACTIVITIES::contains).distinct().toList() : List.<String>of();
        return Map.of("day", LocalDate.parse(row.get("log_day").toString()), "stage", row.get("stage") == null ? "" : row.get("stage"),
                "activities", String.join(", ", actions));
    }
}

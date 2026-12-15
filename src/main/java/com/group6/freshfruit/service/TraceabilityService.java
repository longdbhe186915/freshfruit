package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.FarmRepository;
import com.group6.freshfruit.util.DocumentCode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TraceabilityService {
    private final FarmRepository farm;

    public TraceabilityService(FarmRepository farm) {
        this.farm = farm;
    }

    @Transactional(readOnly = true)
    public Optional<Map<String, Object>> find(String code) {
        var rows = farm.rows("""
                SELECT l.lot_code, p.name AS product_name, l.harvested_on, l.expires_on, g.code AS greenhouse_code,
                       v.name AS variety_name, c.id AS cycle_id, c.start_date, a.value_text AS fields,
                       (SELECT MIN(b.handed_at) FROM handovers b WHERE b.harvest_id = h.id AND b.received_kg > 0) AS handed
                FROM lots l JOIN harvests h ON h.lot_id = l.id JOIN crop_cycles c ON c.id = h.crop_cycle_id
                JOIN greenhouses g ON g.id = c.greenhouse_id JOIN plant_varieties v ON v.id = c.variety_id
                JOIN products p ON p.id = l.product_id
                JOIN app_settings a ON a.shop_id = l.shop_id AND a.setting_key = 'public_trace_fields'
                WHERE l.qr_code = ? AND l.is_public_trace = 1 AND l.accepted_kg > 0
                  AND l.status_code IN ('passed','depleted') AND l.expires_on >= ?
                """, code, DocumentCode.homNay());
        if (rows.isEmpty() || rows.getFirst().get("handed") == null) return Optional.empty();
        var lot = rows.getFirst();
        var allowed = Arrays.stream(String.valueOf(lot.get("fields")).split(",")).map(String::trim).toList();
        var result = new LinkedHashMap<String, Object>();
        for (String key : List.of("lot_code", "product_name", "harvested_on", "expires_on", "greenhouse_code", "variety_name")) {
            if (allowed.contains(key)) result.put(key, lot.get(key));
        }
        result.put("handed", java.time.LocalDateTime.parse(lot.get("handed").toString().replace(' ', 'T')).plusHours(7).toLocalDate());
        for (String key : List.of("harvested_on", "expires_on")) {
            result.computeIfPresent(key, (k, value) -> LocalDate.parse(value.toString()));
        }
        var records = farm.rows("""
                SELECT DATE(r.recorded_at + INTERVAL 7 HOUR) AS log_day, s.name AS stage,
                       SUBSTRING_INDEX(r.note, CHAR(10), 1) AS first_line
                FROM farm_records r LEFT JOIN procedure_stages s ON s.id = r.stage_id
                WHERE r.crop_cycle_id = ? AND r.record_type_code = 'log' AND r.recorded_at <= ?
                  AND DATE(r.recorded_at + INTERVAL 7 HOUR) BETWEEN ? AND ?
                ORDER BY r.recorded_at, r.id
                """, lot.get("cycle_id"), lot.get("handed"), lot.get("start_date"), lot.get("harvested_on"));
        result.put("journal", records.stream().map(TraceabilityService::publicLog).toList());
        return Optional.of(result);
    }

    // Không đưa ghi chú tự do, ảnh hay thông tin nhân viên ra trang công khai.
    static Map<String, Object> publicLog(Map<String, Object> row) {
        String line = String.valueOf(row.get("first_line"));
        String prefix = "[Chăm sóc] ";
        var actions = line.startsWith(prefix) ? Arrays.stream(line.substring(prefix.length()).split(", "))
                .filter(FarmLogService.ACTIVITIES::contains).distinct().toList() : List.<String>of();
        return Map.of("day", LocalDate.parse(row.get("log_day").toString()), "stage", row.get("stage") == null ? "" : row.get("stage"),
                "activities", String.join(", ", actions));
    }
}

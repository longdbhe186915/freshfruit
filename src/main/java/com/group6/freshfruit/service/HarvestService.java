package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.ThuHoachRequest.*;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.TrangTraiRepository;
import com.group6.freshfruit.util.ThoiGian;
import com.group6.freshfruit.util.MaChungTu;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Đề xuất, thu hoạch (tạo lô trong cùng giao dịch), bàn giao, truy xuất.
 * Lô thu hoạch mới: accepted_kg = 0, pending_qc; kho xác nhận sau. Không trả giá nhập cho trang trại.
 */
@Service
@Transactional
public class ThuHoachService {

    private static final String LOTS = "FROM harvests h JOIN lots l ON l.id = h.lot_id JOIN products p ON p.id = l.product_id "
            + "WHERE l.shop_id = ? AND (? = '' OR LOCATE(?, l.lot_code) > 0 OR LOCATE(?, p.name) > 0) ";
    private static final String LOT_COLUMNS = "SELECT l.id, l.lot_code, p.name AS product_name, h.crop_cycle_id, "
            + "CAST(l.harvested_on AS CHAR) AS harvested_on, h.quantity_kg, l.accepted_kg, l.status_code, l.qr_code, l.is_public_trace, "
            + "(SELECT COALESCE(SUM(b.handed_kg),0) FROM handovers b WHERE b.harvest_id = h.id) AS handed_kg, "
            + "(SELECT COUNT(*) FROM handovers b WHERE b.harvest_id = h.id AND b.received_at IS NULL) AS pending_count ";

    private final TrangTraiRepository farm;
    private final SanPhamRepository products;
    private final NguoiDungRepository users;
    private final ObjectMapper json;

    ThuHoachService(TrangTraiRepository farm, SanPhamRepository products, NguoiDungRepository users, ObjectMapper json) {
        this.farm = farm;
        this.products = products;
        this.users = users;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> proposals(int page, int size, String keyword) {
        String q = keyword.trim();
        int limit = limit(size);
        long shop = products.shopId();
        String from = "FROM harvest_proposals d JOIN crop_cycles c ON c.id = d.crop_cycle_id WHERE c.shop_id = ? "
                + "AND (? = '' OR LOCATE(?, d.note) > 0 OR LOCATE(?, d.decision_reason) > 0) ";
        var data = farm.rows("SELECT d.id, d.crop_cycle_id, CAST(DATE(d.proposed_at) AS CHAR) AS proposed_at, d.note, d.decision_code, "
                + "d.decision_reason, (SELECT MAX(h.id) FROM harvests h WHERE h.proposal_id = d.id) AS harvest_id "
                + from + "ORDER BY d.id DESC LIMIT ? OFFSET ?", shop, q, q, q, limit, offset(page, limit));
        return result(data, "SELECT COUNT(*) AS n " + from, shop, q, q, q);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> lots(int page, int size, String keyword) {
        int limit = limit(size);
        long shop = products.shopId();
        String q = keyword.trim();
        var data = farm.rows(LOT_COLUMNS + LOTS + "ORDER BY l.id DESC LIMIT ? OFFSET ?", shop, q, q, q, limit, offset(page, limit));
        return result(data, "SELECT COUNT(*) AS n " + LOTS, shop, q, q, q);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> lot(long id) {
        var result = new LinkedHashMap<>(requireLot(id));
        var history = farm.rows("SELECT id, handed_kg, received_kg, handed_at AS recorded_at, CONCAT('Bàn giao ', handed_kg, ' kg', "
                + "IF(received_at IS NULL, '', CONCAT(', kho nhận ', received_kg, ' kg'))) AS note "
                + "FROM handovers WHERE harvest_id = ? ORDER BY handed_at", result.get("harvest_id"));
        history.forEach(h -> {
            if (h.get("recorded_at") instanceof LocalDateTime utc) h.put("recorded_at", ThoiGian.sangVn(utc));
        });
        result.put("history", history);
        return result;
    }

    /** Sản phẩm cùng loại cây với giống của mùa vụ, để chọn khi tạo lô. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> productsOf(long cycleId) {
        return farm.rows("SELECT p.id, p.name FROM crop_cycles c JOIN plant_varieties v ON v.id = c.variety_id "
                + "JOIN products p ON p.plant_type_id = v.plant_type_id AND p.shop_id = c.shop_id WHERE c.id = ? AND c.shop_id = ? ORDER BY p.name",
                cycleId, products.shopId());
    }

    public long propose(long cycleId, DeXuat f, String email) {
        requireRunning(cycleId);
        // UNIQUE pending_guard: mỗi mùa vụ chỉ một đề xuất đang chờ (trùng trả 409).
        return farm.insert("INSERT INTO harvest_proposals (crop_cycle_id, proposed_by, proposed_at, note) VALUES (?, ?, ?, ?)",
                cycleId, userId(email), ThoiGian.nowUtc(), f.note().trim());
    }

    public void decide(long id, QuyetDinh f, String email) {
        boolean rejected = "rejected".equals(f.decision_code());
        String reason = f.decision_reason() == null ? "" : f.decision_reason().trim();
        if (rejected && reason.isEmpty()) throw LoiApiException.invalid("decision_reason", "Vui lòng ghi lý do từ chối.");
        if (!rejected) {
            var cycles = farm.rows("SELECT c.id FROM crop_cycles c JOIN harvest_proposals d ON d.crop_cycle_id = c.id "
                    + "WHERE d.id = ? AND c.shop_id = ? AND d.decision_code IS NULL FOR UPDATE", id, products.shopId());
            if (cycles.isEmpty()) throw LoiApiException.conflict(null, "Đề xuất không còn chờ quyết định.");
            if (!farm.rows("SELECT id FROM farm_records WHERE crop_cycle_id = ? AND record_type_code = 'incident' "
                    + "AND COALESCE(incident_status_code, '') <> 'resolved' LIMIT 1 FOR UPDATE", cycles.getFirst().get("id")).isEmpty()) {
                throw LoiApiException.conflict(null, "Hãy xử lý hết sự cố của mùa vụ trước khi duyệt thu hoạch.");
            }
        }
        int changed = farm.update("UPDATE harvest_proposals d JOIN crop_cycles c ON c.id = d.crop_cycle_id "
                        + "SET d.decision_code = ?, d.decision_reason = ?, d.decided_by = ?, d.decided_at = ? "
                        + "WHERE d.id = ? AND c.shop_id = ? AND d.decision_code IS NULL",
                f.decision_code(), rejected ? reason : null, userId(email), ThoiGian.nowUtc(), id, products.shopId());
        if (changed == 0) throw LoiApiException.conflict(null, "Đề xuất không còn chờ quyết định.");
    }

    public long harvest(long cycleId, ThuHoach f, String email) {
        requireRunning(cycleId);
        if (!farm.exists("SELECT COUNT(*) FROM harvest_proposals WHERE id = ? AND crop_cycle_id = ? AND decision_code = 'approved'",
                f.proposal_id(), cycleId)) {
            throw LoiApiException.conflict(null, "Đề xuất chưa được duyệt.");
        }
        if (farm.exists("SELECT COUNT(*) FROM harvests WHERE proposal_id = ?", f.proposal_id())) {
            throw LoiApiException.conflict(null, "Đề xuất này đã được thu hoạch.");
        }
        if (f.harvested_on().isAfter(MaChungTu.homNay())) {
            throw LoiApiException.invalid("harvested_on", "Ngày thu hoạch không được ở tương lai.");
        }
        if (f.expires_on().isBefore(f.harvested_on())) {
            throw LoiApiException.invalid("expires_on", "Hạn dùng phải từ ngày thu hoạch trở đi.");
        }
        if (productsOf(cycleId).stream().noneMatch(p -> ((Number) p.get("id")).longValue() == f.product_id())) {
            throw LoiApiException.invalid("product_id", "Sản phẩm không cùng loại cây với mùa vụ.");
        }
        long lotId = farm.insert("INSERT INTO lots (shop_id, lot_code, source_code, product_id, harvested_on, expires_on, accepted_kg, status_code, qr_code, is_public_trace) "
                        + "VALUES (?, ?, 'harvested', ?, ?, ?, 0, 'pending_qc', ?, 0)",
                products.shopId(), MaChungTu.tao("TH"), f.product_id(), f.harvested_on(), f.expires_on(), UUID.randomUUID().toString());
        String photos = f.photos() == null || f.photos().isEmpty() ? null : json.writeValueAsString(f.photos());
        farm.insert("INSERT INTO harvests (crop_cycle_id, proposal_id, lot_id, harvested_on, quantity_kg, harvested_by, photos) VALUES (?, ?, ?, ?, ?, ?, ?)",
                cycleId, f.proposal_id(), lotId, f.harvested_on(), f.quantity_kg(), userId(email), photos);
        // Đợt cuối thì kết thúc mùa vụ và trả nhà kính.
        farm.update("UPDATE crop_cycles SET status_code = ?, occupies_greenhouse = ? WHERE id = ?",
                f.final_harvest() ? "completed" : "harvesting", f.final_harvest() ? 0 : 1, cycleId);
        return lotId;
    }

    public long handOver(long lotId, BanGiao f, String email) {
        var found = farm.rows("SELECT h.id, h.quantity_kg, l.harvested_on FROM harvests h JOIN lots l ON l.id = h.lot_id "
                + "WHERE l.id = ? AND l.shop_id = ? AND l.status_code IN ('passed','pending_qc') FOR UPDATE", lotId, products.shopId());
        if (found.isEmpty()) throw LoiApiException.conflict(null, "Lô không thể bàn giao.");
        var harvest = found.getFirst();
        long harvestId = ((Number) harvest.get("id")).longValue();
        var handed = farm.rows("SELECT handed_kg FROM handovers WHERE harvest_id = ? FOR UPDATE", harvestId)
                .stream().map(b -> (BigDecimal) b.get("handed_kg")).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (handed.add(f.handed_kg()).compareTo((BigDecimal) harvest.get("quantity_kg")) > 0) {
            throw LoiApiException.invalid("handed_kg", "Tổng bàn giao vượt sản lượng thu hoạch.");
        }
        LocalDateTime at = ThoiGian.docNgay(f.handed_at()).orElseThrow(() -> LoiApiException.invalid("handed_at", "Thời gian không hợp lệ."));
        if (at.isAfter(ThoiGian.nowUtc()) || ThoiGian.sangVn(at).substring(0, 10).compareTo(harvest.get("harvested_on").toString()) < 0) {
            throw LoiApiException.invalid("handed_at", "Thời gian bàn giao phải từ ngày thu hoạch đến hiện tại.");
        }
        return farm.insert("INSERT INTO handovers (harvest_id, handed_kg, handed_by, handed_at, condition_note) VALUES (?, ?, ?, ?, ?)",
                harvestId, f.handed_kg(), userId(email), at, f.condition_note());
    }

    public void receive(long id, BigDecimal kg, String email) {
        var found = farm.rows("""
                SELECT b.handed_kg, b.received_at, l.id AS lot_id
                FROM handovers b JOIN harvests h ON h.id = b.harvest_id JOIN lots l ON l.id = h.lot_id
                WHERE b.id = ? AND l.shop_id = ? AND l.status_code IN ('pending_qc','passed')
                  AND l.expires_on >= ? AND b.handed_at <= UTC_TIMESTAMP(3) FOR UPDATE
                """, id, products.shopId(), MaChungTu.homNay());
        if (found.isEmpty() || found.getFirst().get("received_at") != null) {
            throw LoiApiException.conflict(null, "Lần bàn giao không còn chờ nhận hoặc lô không hợp lệ.");
        }
        var line = found.getFirst();
        if (kg.signum() < 0 || kg.compareTo((BigDecimal) line.get("handed_kg")) > 0) {
            throw LoiApiException.invalid("received_kg", "Kg đạt phải từ 0 đến số kg đã giao.");
        }
        int changed = farm.update("UPDATE handovers SET received_kg = ?, received_by = ?, received_at = ? "
                + "WHERE id = ? AND received_at IS NULL", kg, userId(email), ThoiGian.nowUtc(), id);
        if (changed != 1) throw LoiApiException.conflict(null, "Lần bàn giao đã được xác nhận.");
        if (kg.signum() > 0) {
            farm.update("UPDATE lots SET accepted_kg = accepted_kg + ?, status_code = 'passed' WHERE id = ?", kg, line.get("lot_id"));
        }
    }

    public void createQr(long lotId) {
        requireLot(lotId);
        farm.update("UPDATE lots SET qr_code = ? WHERE id = ? AND (qr_code IS NULL OR qr_code = '')",
                UUID.randomUUID().toString(), lotId);
    }

    public void publicTrace(long lotId, boolean visible) {
        var lot = farm.rows("SELECT l.id FROM lots l JOIN harvests h ON h.lot_id = l.id WHERE l.id = ? AND l.shop_id = ? "
                + (visible ? "AND l.status_code = 'passed' AND l.accepted_kg > 0 AND l.qr_code IS NOT NULL "
                + "AND l.expires_on >= ? AND EXISTS (SELECT 1 FROM handovers b WHERE b.harvest_id = h.id AND b.received_kg > 0) " : "")
                + "FOR UPDATE", visible ? new Object[]{lotId, products.shopId(), MaChungTu.homNay()} : new Object[]{lotId, products.shopId()});
        if (lot.isEmpty()) throw LoiApiException.conflict(null, "Chỉ bật QR khi lô còn hạn và đã có kg đạt tại kho.");
        farm.update("UPDATE lots SET is_public_trace = ? WHERE id = ?", visible, lotId);
    }

    private Map<String, Object> requireLot(long id) {
        var found = farm.rows(LOT_COLUMNS + ", h.id AS harvest_id " + LOTS + "AND l.id = ?", products.shopId(), "", "", "", id);
        if (found.isEmpty()) throw LoiApiException.notFound("Không có lô thu hoạch này.");
        return found.get(0);
    }

    private void requireRunning(long cycleId) {
        var found = farm.rows("SELECT status_code FROM crop_cycles WHERE id = ? AND shop_id = ? FOR UPDATE", cycleId, products.shopId());
        if (found.isEmpty()) throw LoiApiException.notFound("Không có mùa vụ này.");
        if (!List.of("approved", "growing", "harvesting").contains((String) found.get(0).get("status_code"))) {
            throw LoiApiException.conflict(null, "Mùa vụ chưa duyệt hoặc đã kết thúc.");
        }
    }

    private long userId(String email) {
        return users.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }

    private Map<String, Object> result(List<Map<String, Object>> data, String countSql, Object... params) {
        return Map.of("data", data, "meta", Map.of("tong", ((Number) farm.rows(countSql, params).get(0).get("n")).longValue()));
    }

    private static int limit(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    private static int offset(int page, int limit) {
        return (Math.min(Math.max(page, 1), 100_000) - 1) * limit;
    }
}

package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.StockSlipRequest;
import com.group6.freshfruit.repository.InventoryRepository;
import com.group6.freshfruit.repository.InventoryRepository.BienTheKho;
import com.group6.freshfruit.repository.InventoryRepository.LoKho;
import com.group6.freshfruit.util.DocumentCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sổ kho: tồn theo lô và phiếu kho đóng gói, hao hụt, hủy, điều chỉnh. Phiếu đã lập không sửa, không xóa.
 * Kiểm trước các điều kiện để báo lỗi rõ; trigger DB là lớp chặn cuối.
 * LUỒNG: shared/ton-kho.js, staff/phieu-kho.js, staff/tong-quan.js -> InventoryController -> InventoryService -> InventoryRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Sổ kho chỉ thêm, không sửa, không xóa (trigger chặn). Sai thì lập phiếu điều chỉnh, đừng tìm cách UPDATE.
 * - Không thêm cột hay biến lưu tồn: tồn luôn tính từ view v_stock_by_lot_variant và hàm fn_lot_*.
 * - Spec: .sdd/specs/feat-kho/SPEC.md.
 */
@Service
@Transactional
public class InventoryService {

    /** Mã loại phiếu trong DB -> mã màn hình dùng. */
    private static final Map<String, String> LOAI = Map.of("packing", "dong_goi", "receipt", "nhap", "reserve", "giu",
            "release", "nha", "issue", "xuat", "disposal", "huy", "loss", "hao_hut", "adjustment", "dieu_chinh",
            "expiry_lock", "khoa_lo", "return_in", "hoan_ve");

    private final InventoryRepository kho;
    private final UserRepository people;

    InventoryService(InventoryRepository kho, UserRepository people) {
        this.people = people;
        this.kho = kho;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> stock() {
        return kho.stock();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        return kho.overview();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> docs() {
        return kho.docs().stream().map(InventoryService::screenType).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> doc(long id) {
        var doc = screenType(kho.doc(id).orElseThrow(() -> ApiException.notFound("Không có phiếu kho này.")));
        doc.put("dong", kho.docLines(id));
        return doc;
    }

    /** Lập một phiếu một dòng, trả {id, ma}. */
    public Map<String, Object> create(StockSlipRequest form, String email) {
        long userId = people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
        var lot = kho.lot(form.lo_id()).orElseThrow(() -> ApiException.invalid("lo_id", "Không có lô này."));
        String reason = form.ly_do() == null || form.ly_do().isBlank() ? null : form.ly_do().trim();
        String type;
        Long variantId = null;
        int quantity = 0;
        BigDecimal kg = BigDecimal.ZERO, cost;
        switch (form.loai()) {
            case "dong_goi" -> {
                type = "packing";
                var variant = variantOf(form, lot);
                quantity = positive(form.so_luong(), "so_luong");
                kg = variant.kgPerUnit().multiply(BigDecimal.valueOf(quantity));
                if (!"passed".equals(lot.status())) throw ApiException.conflict("lo_id", "Lô chưa đạt hoặc đã bị khóa.");
                BigDecimal left = kho.rawKg(lot.id());
                if (kg.compareTo(left) > 0) throw ApiException.invalid("so_luong", "Vượt kg còn lại của lô, chỉ còn " + left.stripTrailingZeros().toPlainString() + " kg.");
                variantId = form.sku_id();
                cost = perUnit(lot, variant);
            }
            case "hao_hut" -> {
                type = "loss";
                kg = form.khoi_luong_kg() == null || form.khoi_luong_kg().signum() <= 0 ? bad("khoi_luong_kg") : form.khoi_luong_kg();
                reason = required(reason);
                if (kg.compareTo(kho.rawKg(lot.id())) > 0) throw ApiException.invalid("khoi_luong_kg", "Hao hụt vượt kg còn lại của lô.");
                kg = kg.negate();
                cost = costPerKg(lot);
            }
            case "huy" -> {
                type = "disposal";
                var variant = variantOf(form, lot);
                int n = positive(form.so_luong(), "so_luong");
                reason = required(reason);
                long free = kho.onHand(lot.id(), form.sku_id()) - kho.reserved(lot.id(), form.sku_id());
                if (n > free) throw ApiException.invalid("so_luong", "Vượt tồn khả dụng, chỉ còn " + free + ".");
                quantity = -n;
                variantId = form.sku_id();
                cost = perUnit(lot, variant);
            }
            default -> {
                type = "adjustment";
                var variant = variantOf(form, lot);
                if (form.so_dem() == null || form.so_dem() < 0) bad("so_dem");
                reason = required(reason);
                long onHand = kho.onHand(lot.id(), form.sku_id());
                if (form.so_dem() == onHand) throw ApiException.invalid("so_dem", "Số đếm trùng tồn hệ thống, không cần điều chỉnh.");
                if (form.so_dem() < kho.reserved(lot.id(), form.sku_id())) throw ApiException.invalid("so_dem", "Số đếm thấp hơn số đang giữ cho đơn.");
                quantity = (int) (form.so_dem() - onHand);
                variantId = form.sku_id();
                cost = perUnit(lot, variant);
            }
        }
        String docNo = DocumentCode.tao("PK");
        long docId = kho.insertDoc(people.shopId(), docNo, type, reason, userId);
        kho.insertLine(docId, lot.id(), variantId, quantity, kg, cost);
        return Map.of("id", docId, "ma", docNo);
    }

    private BienTheKho variantOf(StockSlipRequest form, LoKho lot) {
        if (form.sku_id() == null) throw ApiException.invalid("sku_id", "Chọn SKU.");
        var variant = kho.variant(form.sku_id()).orElseThrow(() -> ApiException.invalid("sku_id", "Không có SKU này."));
        if (variant.productId() != lot.productId()) throw ApiException.invalid("sku_id", "SKU không thuộc sản phẩm của lô.");
        return variant;
    }

    private static int positive(Integer value, String field) {
        if (value == null || value <= 0) throw ApiException.invalid(field, "Số lượng phải lớn hơn 0.");
        return value;
    }

    private static BigDecimal bad(String field) {
        throw ApiException.invalid(field, "Giá trị không hợp lệ.");
    }

    private static String required(String reason) {
        if (reason == null) throw ApiException.invalid("ly_do", "Batchại phiếu này cần lý do.");
        return reason;
    }

    private static BigDecimal costPerKg(LoKho lot) {
        if (lot.costPerKg() == null) throw ApiException.conflict("lo_id", "Lô chưa có giá nhập.");
        return lot.costPerKg();
    }

    /** Giá vốn một đơn vị bán = giá nhập mỗi kg nhân kg mỗi đơn vị. */
    private static BigDecimal perUnit(LoKho lot, BienTheKho variant) {
        return costPerKg(lot).multiply(variant.kgPerUnit()).setScale(2, RoundingMode.HALF_UP);
    }

    private static Map<String, Object> screenType(Map<String, Object> doc) {
        var out = new LinkedHashMap<>(doc);
        out.compute("loai", (k, v) -> LOAI.getOrDefault(String.valueOf(v), String.valueOf(v)));
        return out;
    }
}

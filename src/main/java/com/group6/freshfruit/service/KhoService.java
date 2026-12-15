package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.PhieuKhoRequest;
import com.group6.freshfruit.repository.KhoRepository;
import com.group6.freshfruit.repository.KhoRepository.BienTheKho;
import com.group6.freshfruit.repository.KhoRepository.LoKho;
import com.group6.freshfruit.util.MaChungTu;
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
 * LUỒNG: shared/ton-kho.js, staff/phieu-kho.js, staff/tong-quan.js -> KhoController -> KhoService -> KhoRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Sổ kho chỉ thêm, không sửa, không xóa (trigger chặn). Sai thì lập phiếu điều chỉnh, đừng tìm cách UPDATE.
 * - Không thêm cột hay biến lưu tồn: tồn luôn tính từ view v_stock_by_lot_variant và hàm fn_lot_*.
 * - Spec: .sdd/specs/feat-kho/SPEC.md.
 */
@Service
@Transactional
public class KhoService {

    /** Mã loại phiếu trong DB -> mã màn hình dùng. */
    private static final Map<String, String> LOAI = Map.of("packing", "dong_goi", "receipt", "nhap", "reserve", "giu",
            "release", "nha", "issue", "xuat", "disposal", "huy", "loss", "hao_hut", "adjustment", "dieu_chinh",
            "expiry_lock", "khoa_lo", "return_in", "hoan_ve");

    private final KhoRepository kho;
    private final NguoiDungRepository people;

    KhoService(KhoRepository kho, NguoiDungRepository people) {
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
        return kho.docs().stream().map(KhoService::screenType).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> doc(long id) {
        var doc = screenType(kho.doc(id).orElseThrow(() -> LoiApiException.notFound("Không có phiếu kho này.")));
        doc.put("dong", kho.docLines(id));
        return doc;
    }

    /** Lập một phiếu một dòng, trả {id, ma}. */
    public Map<String, Object> create(PhieuKhoRequest form, String email) {
        long userId = people.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
        var lot = kho.lot(form.lo_id()).orElseThrow(() -> LoiApiException.invalid("lo_id", "Không có lô này."));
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
                if (!"passed".equals(lot.status())) throw LoiApiException.conflict("lo_id", "Lô chưa đạt hoặc đã bị khóa.");
                BigDecimal left = kho.rawKg(lot.id());
                if (kg.compareTo(left) > 0) throw LoiApiException.invalid("so_luong", "Vượt kg còn lại của lô, chỉ còn " + left.stripTrailingZeros().toPlainString() + " kg.");
                variantId = form.sku_id();
                cost = perUnit(lot, variant);
            }
            case "hao_hut" -> {
                type = "loss";
                kg = form.khoi_luong_kg() == null || form.khoi_luong_kg().signum() <= 0 ? bad("khoi_luong_kg") : form.khoi_luong_kg();
                reason = required(reason);
                if (kg.compareTo(kho.rawKg(lot.id())) > 0) throw LoiApiException.invalid("khoi_luong_kg", "Hao hụt vượt kg còn lại của lô.");
                kg = kg.negate();
                cost = costPerKg(lot);
            }
            case "huy" -> {
                type = "disposal";
                var variant = variantOf(form, lot);
                int n = positive(form.so_luong(), "so_luong");
                reason = required(reason);
                long free = kho.onHand(lot.id(), form.sku_id()) - kho.reserved(lot.id(), form.sku_id());
                if (n > free) throw LoiApiException.invalid("so_luong", "Vượt tồn khả dụng, chỉ còn " + free + ".");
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
                if (form.so_dem() == onHand) throw LoiApiException.invalid("so_dem", "Số đếm trùng tồn hệ thống, không cần điều chỉnh.");
                if (form.so_dem() < kho.reserved(lot.id(), form.sku_id())) throw LoiApiException.invalid("so_dem", "Số đếm thấp hơn số đang giữ cho đơn.");
                quantity = (int) (form.so_dem() - onHand);
                variantId = form.sku_id();
                cost = perUnit(lot, variant);
            }
        }
        String docNo = MaChungTu.tao("PK");
        long docId = kho.insertDoc(people.shopId(), docNo, type, reason, userId);
        kho.insertLine(docId, lot.id(), variantId, quantity, kg, cost);
        return Map.of("id", docId, "ma", docNo);
    }

    public record DongNhanHoan(long loId,long skuId,int dat,BigDecimal giaVon) {}

    /** Nguoi goi da khoa van don/lo va kiem so luong, phieu cung transaction voi bien ban. */
    public Long nhanHoan(long orderId,java.util.List<DongNhanHoan> lines,String reason,String email) {
        if(lines.isEmpty()) return null;
        long actor=people.userId(email).orElseThrow(()->LoiApiException.notFound("Không có tài khoản."));
        long doc=kho.insertReturnDoc(people.shopId(),orderId,MaChungTu.tao("PK"),reason,actor);
        for(var line:lines) {
            kho.restoreDepleted(line.loId());
            kho.insertLine(doc,line.loId(),line.skuId(),line.dat(),BigDecimal.ZERO,line.giaVon());
        }
        return doc;
    }

    private BienTheKho variantOf(PhieuKhoRequest form, LoKho lot) {
        if (form.sku_id() == null) throw LoiApiException.invalid("sku_id", "Chọn SKU.");
        var variant = kho.variant(form.sku_id()).orElseThrow(() -> LoiApiException.invalid("sku_id", "Không có SKU này."));
        if (variant.productId() != lot.productId()) throw LoiApiException.invalid("sku_id", "SKU không thuộc sản phẩm của lô.");
        return variant;
    }

    private static int positive(Integer value, String field) {
        if (value == null || value <= 0) throw LoiApiException.invalid(field, "Số lượng phải lớn hơn 0.");
        return value;
    }

    private static BigDecimal bad(String field) {
        throw LoiApiException.invalid(field, "Giá trị không hợp lệ.");
    }

    private static String required(String reason) {
        if (reason == null) throw LoiApiException.invalid("ly_do", "Loại phiếu này cần lý do.");
        return reason;
    }

    private static BigDecimal costPerKg(LoKho lot) {
        if (lot.costPerKg() == null) throw LoiApiException.conflict("lo_id", "Lô chưa có giá nhập.");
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

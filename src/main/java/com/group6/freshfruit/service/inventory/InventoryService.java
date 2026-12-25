package com.group6.freshfruit.service.inventory;

import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.LowStockRequest;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.inventory.InventoryRepository.BienTheKho;
import com.group6.freshfruit.repository.inventory.InventoryRepository.LoKho;
import com.group6.freshfruit.util.DocumentCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sổ kho: tồn theo lô và phiếu kho hao hụt, hủy, điều chỉnh. Phiếu đã lập không sửa, không xóa.
 * Đóng gói không còn là thao tác của nhân viên: OrderService ghi phiếu `packing` khi đặt đơn, đúng số gói đơn cần.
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

    /** Tồn theo lô và SKU cho màn tồn kho. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> stock() {
        return kho.stock();
    }

    /** Số liệu tổng quan, dùng cho màn tổng quan và thông báo hằng ngày. */
    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        return kho.overview();
    }

    /** Tổng kho (kg) và ngưỡng cảnh báo của từng sản phẩm. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> productStock() {
        return kho.productStock();
    }

    /**
     * Chi tiết tồn kho một sản phẩm. Tiền bán, giá vốn và lãi chỉ trả cho chủ shop; nhân viên kho chỉ thấy số lượng.
     * Lãi = doanh thu dòng đơn đã giao trừ giá vốn phiếu xuất; chưa trừ hoàn tiền, không gồm dòng combo (xem báo cáo doanh thu để đối soát).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> productDetail(long productId, boolean owner) {
        // Sản phẩm không thuộc cửa hàng của người đăng nhập thì coi như không tồn tại.
        if (kho.productShop(productId).filter(s -> s == people.shopId()).isEmpty()) throw ApiException.notFound("Không có sản phẩm này.");
        var variants = kho.variantSales(productId).stream().map(row -> {
            var v = new LinkedHashMap<>(row);
            var money = (BigDecimal) v.remove("doanh_thu");
            var cost = (BigDecimal) v.remove("gia_von");
            long sold = ((Number) v.get("da_ban")).longValue();
            // Chỉ chủ shop nhận các trường tiền; với nhân viên, JSON không có các trường này.
            if (owner) {
                v.put("doanh_thu", money);
                v.put("gia_von", cost);
                v.put("gia_von_goi", sold == 0 ? null : cost.divide(BigDecimal.valueOf(sold), 0, RoundingMode.HALF_UP));
                v.put("lai", money.subtract(cost));
            }
            return (Map<String, Object>) v;
        }).toList();
        return Map.of("san_pham", kho.productStockOf(productId).orElseThrow(() -> ApiException.notFound("Không có sản phẩm này.")),
                "lo", kho.lotKg(productId), "bien_the", variants, "lo_bien_the", kho.variantLots(productId));
    }

    /** Chủ shop đặt ngưỡng cảnh báo cho một sản phẩm; null là bỏ ngưỡng. */
    public void setLowStock(long productId, LowStockRequest form) {
        long shopId = people.shopId();
        // Không cho đặt ngưỡng cho sản phẩm của cửa hàng khác.
        if (kho.productShop(productId).filter(s -> s == shopId).isEmpty()) {
            throw ApiException.notFound("Không có sản phẩm này.");
        }
        kho.saveLowStockKg(shopId, productId, form.nguong_kg());
    }

    /** Danh sách phiếu kho, đổi mã loại sang mã màn hình. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> docs() {
        return kho.docs().stream().map(InventoryService::screenType).toList();
    }

    /** Một phiếu kho kèm các dòng của nó. */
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
        // Điều chỉnh mà không chọn SKU nghĩa là đếm cả lô theo kg.
        if ("dieu_chinh".equals(form.loai()) && form.sku_id() == null) return adjustLot(form, lot, reason, userId);
        String type;
        Long variantId = null;
        int quantity = 0;
        BigDecimal kg = BigDecimal.ZERO, cost;
        switch (form.loai()) {
            // Hao hụt: trừ kg thô, không vượt kg còn lại, ghi số âm.
            case "hao_hut" -> {
                type = "loss";
                kg = form.khoi_luong_kg() == null || form.khoi_luong_kg().signum() <= 0 ? bad("khoi_luong_kg") : form.khoi_luong_kg();
                reason = required(reason);
                if (kg.compareTo(kho.rawKg(lot.id())) > 0) throw ApiException.invalid("khoi_luong_kg", "Hao hụt vượt kg còn lại của lô.");
                kg = kg.negate();
                cost = costPerKg(lot);
            }
            // Hủy: bỏ gói đã đóng, chỉ hủy được gói rảnh (tồn trừ số đang giữ cho đơn).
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
            // Điều chỉnh theo SKU: nhập số gói đếm được, ghi phần chênh; không được thấp hơn số đang giữ.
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
        // Qua hết kiểm tra mới ghi: một phiếu và một dòng.
        String docNo = DocumentCode.tao("PK");
        long docId = kho.insertDoc(people.shopId(), docNo, type, reason, userId);
        kho.insertLine(docId, lot.id(), variantId, quantity, kg, cost);
        return Map.of("id", docId, "ma", docNo);
    }

    /**
     * Điều chỉnh theo kg của cả lô: khoi_luong_kg là số kg đếm thực (gồm cả gói đã đóng). Gói chỉ là cách ghi sổ nên người dùng không phải nghĩ tới.
     * Thiếu thì trừ kg thô bằng phiếu hao hụt, chưa đủ thì hủy gói rảnh (không động tới gói đang giữ cho đơn); gói hủy dư kg thì cộng lại kg thô.
     * Dư thì cộng vào kg thô. Kiểm xong mới ghi, nên lỗi không để lại phiếu dở.
     */
    private Map<String, Object> adjustLot(StockSlipRequest form, LoKho lot, String reason, long userId) {
        if (form.khoi_luong_kg() == null || form.khoi_luong_kg().signum() < 0) bad("khoi_luong_kg");
        reason = required(reason);
        BigDecimal cost = costPerKg(lot);
        BigDecimal raw = kho.rawKg(lot.id());
        record Pack(long variantId, BigDecimal kgPer, long onHand, long free, BienTheKho variant) {}
        var packs = new java.util.ArrayList<Pack>();
        BigDecimal total = raw;
        // Tổng tồn của lô = kg thô + kg nằm trong các gói.
        for (long variantId : kho.packedVariants(lot.id())) {
            var variant = kho.variant(variantId).orElseThrow();
            long onHand = kho.onHand(lot.id(), variantId);
            packs.add(new Pack(variantId, variant.kgPerUnit(), onHand, onHand - kho.reserved(lot.id(), variantId), variant));
            total = total.add(variant.kgPerUnit().multiply(BigDecimal.valueOf(onHand)));
        }
        BigDecimal diff = form.khoi_luong_kg().subtract(total);
        if (diff.signum() == 0) throw ApiException.invalid("khoi_luong_kg", "Số đếm trùng tồn hệ thống, không cần điều chỉnh.");
        // loss: kg thô bị trừ; dispose: số gói phải hủy; back: kg cộng vào kg thô.
        BigDecimal loss = BigDecimal.ZERO, back = BigDecimal.ZERO;
        var dispose = new LinkedHashMap<Pack, Integer>();
        if (diff.signum() > 0) back = diff;
        else {
            // Thiếu: trừ kg thô trước, còn thiếu mới hủy gói rảnh.
            BigDecimal need = diff.negate();
            loss = need.min(raw);
            BigDecimal rest = need.subtract(loss);
            for (var p : packs) {
                if (rest.signum() <= 0) break;
                if (p.free() <= 0) continue;
                // Làm tròn lên số gói; kg hủy dư được cộng lại vào kg thô.
                int n = (int) Math.min(p.free(), rest.divide(p.kgPer(), 0, RoundingMode.CEILING).longValue());
                dispose.put(p, n);
                rest = rest.subtract(p.kgPer().multiply(BigDecimal.valueOf(n)));
            }
            if (rest.signum() > 0) throw ApiException.invalid("khoi_luong_kg", "Số đếm thấp hơn phần hàng đang giữ cho đơn, không điều chỉnh được.");
            back = rest.negate();
        }
        // Ghi tối đa ba phiếu: hao hụt, hủy gói, điều chỉnh tăng.
        Map<String, Object> first = null;
        if (loss.signum() > 0) first = slip(lot, "loss", reason, userId, null, 0, loss.negate(), cost);
        if (!dispose.isEmpty()) {
            long docId = kho.insertDoc(people.shopId(), DocumentCode.tao("PK"), "disposal", reason, userId);
            for (var e : dispose.entrySet()) kho.insertLine(docId, lot.id(), e.getKey().variantId(), -e.getValue(), BigDecimal.ZERO, perUnit(lot, e.getKey().variant()));
        }
        if (back.signum() > 0) {
            var made = slip(lot, "adjustment", reason, userId, null, 0, back, cost);
            if (first == null) first = made;
        }
        return first != null ? first : Map.of();
    }

    /** Lập một phiếu có một dòng, trả {id, ma}. */
    private Map<String, Object> slip(LoKho lot, String type, String reason, long userId, Long variantId, int quantity, BigDecimal kg, BigDecimal cost) {
        String docNo = DocumentCode.tao("PK");
        long docId = kho.insertDoc(people.shopId(), docNo, type, reason, userId);
        kho.insertLine(docId, lot.id(), variantId, quantity, kg, cost);
        return Map.of("id", docId, "ma", docNo);
    }

    /**
     * Tự hủy hàng của mọi lô đã quá hạn dùng: phiếu hủy cho gói đã đóng chưa giữ cho đơn, phiếu hao hụt cho kg thô.
     * Người lập là chủ shop đầu tiên đang hoạt động, lý do ghi rõ là tự động. Lô chưa có giá nhập thì bỏ qua (không có giá vốn để ghi sổ).
     * Phần đã giữ cho đơn còn chờ xử lý được hủy ở lượt chạy sau khi đơn nhả hàng.
     * Trả {so_lo, so_phieu, lo_thieu_gia}.
     */
    public Map<String, Object> disposeExpired() {
        long shopId = people.shopId();
        long owner = people.ownerId().orElseThrow(() -> ApiException.notFound("Không có chủ shop đang hoạt động để lập phiếu."));
        int lots = 0, slips = 0, noCost = 0;
        // Duyệt từng lô quá hạn còn hàng.
        for (long lotId : kho.expiredLotsWithStock()) {
            var lot = kho.lot(lotId).orElseThrow();
            // Đếm số lô thiếu giá nhập để báo chủ shop xử lý.
            if (lot.costPerKg() == null) { noCost++; continue; }
            int made = 0;
            for (long variantId : kho.packedVariants(lotId)) {
                long free = kho.onHand(lotId, variantId) - kho.reserved(lotId, variantId);
                if (free <= 0) continue;
                String docNo = DocumentCode.tao("PK");
                long docId = kho.insertDoc(shopId, docNo, "disposal", AUTO_REASON, owner);
                kho.insertLine(docId, lotId, variantId, (int) -free, BigDecimal.ZERO, perUnit(lot, kho.variant(variantId).orElseThrow()));
                made++;
            }
            BigDecimal raw = kho.rawKg(lotId);
            if (raw.signum() > 0) {
                String docNo = DocumentCode.tao("PK");
                long docId = kho.insertDoc(shopId, docNo, "loss", AUTO_REASON, owner);
                kho.insertLine(docId, lotId, null, 0, raw.negate(), lot.costPerKg());
                made++;
            }
            if (made > 0) lots++;
            slips += made;
        }
        return Map.of("so_lo", lots, "so_phieu", slips, "lo_thieu_gia", noCost);
    }

    private static final String AUTO_REASON = "Tự động: lô đã quá hạn sử dụng.";

    public record DongNhanHoan(long loId,long skuId,int dat,BigDecimal giaVon) {}

    /** Nguoi goi da khoa van don/lo va kiem so luong, phieu cung transaction voi bien ban. */
    public Long nhanHoan(long orderId,java.util.List<DongNhanHoan> lines,String reason,String email) {
        if(lines.isEmpty()) return null;
        long actor=people.userId(email).orElseThrow(()->ApiException.notFound("Không có tài khoản."));
        long doc=kho.insertReturnDoc(people.shopId(),orderId,DocumentCode.tao("PK"),reason,actor);
        // Mỗi dòng: khôi phục lô đã hết hàng (nếu cần) rồi cộng số gói đạt về kho.
        for(var line:lines) {
            kho.restoreDepleted(line.loId());
            kho.insertLine(doc,line.loId(),line.skuId(),line.dat(),BigDecimal.ZERO,line.giaVon());
        }
        return doc;
    }

    /** SKU phải tồn tại và thuộc đúng sản phẩm của lô. */
    private BienTheKho variantOf(StockSlipRequest form, LoKho lot) {
        if (form.sku_id() == null) throw ApiException.invalid("sku_id", "Chọn SKU.");
        var variant = kho.variant(form.sku_id()).orElseThrow(() -> ApiException.invalid("sku_id", "Không có SKU này."));
        if (variant.productId() != lot.productId()) throw ApiException.invalid("sku_id", "SKU không thuộc sản phẩm của lô.");
        return variant;
    }

    /** Số lượng bắt buộc lớn hơn 0. */
    private static int positive(Integer value, String field) {
        if (value == null || value <= 0) throw ApiException.invalid(field, "Số lượng phải lớn hơn 0.");
        return value;
    }

    /** Ném lỗi giá trị không hợp lệ; khai báo trả BigDecimal để dùng được trong biểu thức. */
    private static BigDecimal bad(String field) {
        throw ApiException.invalid(field, "Giá trị không hợp lệ.");
    }

    /** Bắt buộc có lý do. */
    private static String required(String reason) {
        if (reason == null) throw ApiException.invalid("ly_do", "Loại phiếu này cần lý do.");
        return reason;
    }

    /** Giá nhập mỗi kg; lô chưa có giá thì từ chối. */
    private static BigDecimal costPerKg(LoKho lot) {
        if (lot.costPerKg() == null) throw ApiException.conflict("lo_id", "Lô chưa có giá nhập.");
        return lot.costPerKg();
    }

    /** Giá vốn một đơn vị bán = giá nhập mỗi kg nhân kg mỗi đơn vị. */
    private static BigDecimal perUnit(LoKho lot, BienTheKho variant) {
        return costPerKg(lot).multiply(variant.kgPerUnit()).setScale(2, RoundingMode.HALF_UP);
    }

    /** Đổi mã loại phiếu trong DB sang mã màn hình dùng. */
    private static Map<String, Object> screenType(Map<String, Object> doc) {
        var out = new LinkedHashMap<>(doc);
        out.compute("loai", (k, v) -> LOAI.getOrDefault(String.valueOf(v), String.valueOf(v)));
        return out;
    }
}

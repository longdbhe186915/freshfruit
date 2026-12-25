package com.group6.freshfruit.service.inventory;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.CostPriceRequest;
import com.group6.freshfruit.repository.inventory.BatchRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lô hàng: danh sách, chi tiết, giá nhập lô thu hoạch, khóa lô hết hạn.
 * LUỒNG: shared/lo.js -> BatchController -> BatchService -> BatchRepository.
 */
@Service
@Transactional
public class BatchService {

    private final BatchRepository lots;

    BatchService(BatchRepository lots) {
        this.lots = lots;
    }

    /** Mọi lô, mỗi lô kèm các SKU đang bán của sản phẩm và lịch sử khóa. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        var skus = skuByProduct();
        return lots.list().stream().map(l -> withSku(l, skus)).toList();
    }

    /** Chi tiết một lô, dữ liệu kèm giống danh sách. */
    @Transactional(readOnly = true)
    public Map<String, Object> get(long id) {
        return withSku(find(id), skuByProduct());
    }

    /** Dữ liệu tem QR của một SKU trong lô. */
    @Transactional(readOnly = true)
    public Map<String, Object> label(long id, long skuId) {
        var lot = find(id);
        var sku = skuByProduct().getOrDefault(lot.get("product_id"), List.of()).stream()
                .filter(s -> ((Number) s.get("id")).longValue() == skuId).findFirst()
                .orElseThrow(() -> ApiException.invalid("sku_id", "SKU không thuộc sản phẩm của lô."));
        return Map.of("ten_san_pham", lot.get("ten_san_pham"), "sku", sku.get("sku"), "ma_lo", lot.get("ma_lo"), "han_dung", lot.get("han_dung"),
                "qr_code", lot.getOrDefault("qr_code", ""));
    }

    /** Nhập giá cho lô thu hoạch; lô mua ngoài hoặc đã có giá thì từ chối. */
    public void setCost(long id, CostPriceRequest form) {
        find(id);
        if (lots.setCost(id, form.gia_nhap_kg()) == 0) {
            throw ApiException.conflict("gia_nhap_kg", "Chỉ lô thu hoạch chưa có giá nhập mới nhập được.");
        }
    }

    /** Tạm dừng hoặc mở bán lại một lô. */
    public void setSalesPaused(long id, boolean paused) {
        find(id);
        if (lots.setSalesPaused(id, paused) == 0) {
            throw ApiException.conflict("tam_dung", "Chỉ lô còn dùng được mới tạm dừng hoặc mở bán lại được.");
        }
    }

    /** Khóa mọi lô quá hạn, trả số lô vừa khóa. Dùng bởi ExpiredLotScheduler (tự động) và BatchController (bằng tay). */
    public Map<String, Object> lockExpired() {
        return Map.of("so_lo_khoa", lots.lockExpired());
    }

    /** Tìm lô theo id, không có thì báo lỗi. */
    private Map<String, Object> find(long id) {
        return lots.find(id).orElseThrow(() -> ApiException.notFound("Không có lô này."));
    }

    /** Gom các SKU đang bán theo sản phẩm, lấy một lượt để không truy vấn từng lô. */
    private Map<Object, List<Map<String, Object>>> skuByProduct() {
        return lots.sellingVariants().stream().collect(Collectors.groupingBy(v -> v.get("product_id")));
    }

    /** Thêm vào lô danh sách SKU và lịch sử khóa (suy từ ngày khóa). */
    private static Map<String, Object> withSku(Map<String, Object> lot, Map<Object, List<Map<String, Object>>> skus) {
        var out = new LinkedHashMap<>(lot);
        out.put("sku", skus.getOrDefault(lot.get("product_id"), List.of()));
        Object lockedOn = lot.get("ngay_khoa");
        out.put("lich_su_khoa", lockedOn == null ? List.of() : List.of(Map.of("thoi_diem", lockedOn, "ly_do", "Lô đã quá hạn dùng.")));
        return out;
    }
}

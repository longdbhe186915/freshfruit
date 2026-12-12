package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.GiaNhapRequest;
import com.group6.freshfruit.repository.LoRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lô hàng: danh sách, chi tiết, giá nhập lô thu hoạch, khóa lô hết hạn.
 * LUỒNG: shared/lo.js -> LoController -> LoService -> LoRepository.
 */
@Service
@Transactional
public class LoService {

    private final LoRepository lots;

    LoService(LoRepository lots) {
        this.lots = lots;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        var skus = skuByProduct();
        return lots.list().stream().map(l -> withSku(l, skus)).toList();
    }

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
                .orElseThrow(() -> LoiApiException.invalid("sku_id", "SKU không thuộc sản phẩm của lô."));
        return Map.of("ten_san_pham", lot.get("ten_san_pham"), "sku", sku.get("sku"), "ma_lo", lot.get("ma_lo"), "han_dung", lot.get("han_dung"));
    }

    public void setCost(long id, GiaNhapRequest form) {
        find(id);
        if (lots.setCost(id, form.gia_nhap_kg()) == 0) {
            throw LoiApiException.conflict("gia_nhap_kg", "Chỉ lô thu hoạch chưa có giá nhập mới nhập được.");
        }
    }

    public Map<String, Object> lockExpired() {
        return Map.of("so_lo_khoa", lots.lockExpired());
    }

    private Map<String, Object> find(long id) {
        return lots.find(id).orElseThrow(() -> LoiApiException.notFound("Không có lô này."));
    }

    private Map<Object, List<Map<String, Object>>> skuByProduct() {
        return lots.sellingVariants().stream().collect(Collectors.groupingBy(v -> v.get("product_id")));
    }

    private static Map<String, Object> withSku(Map<String, Object> lot, Map<Object, List<Map<String, Object>>> skus) {
        var out = new LinkedHashMap<>(lot);
        out.put("sku", skus.getOrDefault(lot.get("product_id"), List.of()));
        Object lockedOn = lot.get("ngay_khoa");
        out.put("lich_su_khoa", lockedOn == null ? List.of() : List.of(Map.of("thoi_diem", lockedOn, "ly_do", "Lô đã quá hạn dùng.")));
        return out;
    }
}

package com.group6.freshfruit.controller.inventory;

import com.group6.freshfruit.dto.inventory.CostPriceRequest;
import com.group6.freshfruit.dto.catalog.SalesPausedRequest;
import com.group6.freshfruit.service.inventory.BatchService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API lô hàng, gọi từ static/js/shared/lo.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri")
class BatchController {

    private final BatchService service;

    BatchController(BatchService service) {
        this.service = service;
    }

    /** GET /lo: danh sách lô cho màn tồn kho. */
    @GetMapping("/lo")
    Object list() {
        return service.list();
    }

    /** GET /lo/{id}: chi tiết một lô. */
    @GetMapping("/lo/{id}")
    Object get(@PathVariable Long id) {
        return service.get(id);
    }

    /** GET /lo/{id}/tem: dữ liệu in tem QR cho một SKU của lô. */
    @GetMapping("/lo/{id}/tem")
    Object label(@PathVariable Long id, @RequestParam("sku_id") Long skuId) {
        return service.label(id, skuId);
    }

    /** PATCH /lo/{id}: chủ nhà vườn nhập giá cho lô thu hoạch chưa có giá. */
    @PatchMapping("/lo/{id}")
    Object setCost(@PathVariable Long id, @Valid @RequestBody CostPriceRequest form) {
        service.setCost(id, form);
        return Map.of("ok", true);
    }

    /** Chủ shop tạm dừng hoặc mở bán lại một lô; đơn mới không lấy hàng từ lô đang dừng. Hạn dùng vẫn chạy. */
    @PatchMapping("/lo/{id}/tam-dung")
    Object setSalesPaused(@PathVariable Long id, @Valid @RequestBody SalesPausedRequest form) {
        service.setSalesPaused(id, form.tam_dung());
        return Map.of("ok", true);
    }

    /** POST /tac-vu/khoa-lo-het-han: chủ shop khóa bằng tay các lô đã quá hạn (chỉ khóa, không hủy hàng). */
    @PostMapping("/tac-vu/khoa-lo-het-han")
    Object lockExpired() {
        return service.lockExpired();
    }
}

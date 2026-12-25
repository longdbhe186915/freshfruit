package com.group6.freshfruit.controller.inventory;

import com.group6.freshfruit.dto.inventory.UpdateSupplierRequest;
import com.group6.freshfruit.dto.inventory.AddSupplierRequest;
import com.group6.freshfruit.dto.inventory.SupplierProductsRequest;
import com.group6.freshfruit.service.inventory.SupplierService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API nhà cung cấp, gọi từ static/js/shop-owner/nha-cung-cap.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api")
class SupplierController {

    private final SupplierService service;

    SupplierController(SupplierService service) {
        this.service = service;
    }

    /** GET /nha-cung-cap: danh sách nhà cung cấp cho bảng ở màn Nhà cung cấp và ô chọn ở màn Nhập hàng. */
    @GetMapping("/quan-tri/nha-cung-cap")
    Object list() {
        return service.list();
    }

    /** GET /nha-cung-cap/{id}/phieu-mua: lịch sử mua, dùng cho nút "Lịch sử mua". */
    @GetMapping("/quan-tri/nha-cung-cap/{id}/phieu-mua")
    Object receipts(@PathVariable Long id) {
        return service.receiptsOf(id);
    }

    /** Mọi sản phẩm kèm nhà cung cấp hiện tại; chủ shop và nhân viên kho đều xem được. */
    @GetMapping("/quan-tri/nha-cung-cap/san-pham")
    Object productAssignments() {
        return service.productAssignments();
    }

    /** Chủ shop gắn/bỏ sản phẩm: gửi toàn bộ danh sách sản phẩm của nhà cung cấp. */
    @PutMapping("/quan-tri/nha-cung-cap/{id}/san-pham")
    Object setProducts(@PathVariable Long id, @Valid @RequestBody SupplierProductsRequest form) {
        service.setProducts(id, form);
        return Map.of("ok", true);
    }

    /** POST /nha-cung-cap: chủ shop thêm nhà cung cấp, trả id mới. */
    @PostMapping("/quan-tri/nha-cung-cap")
    Object create(@Valid @RequestBody AddSupplierRequest form) {
        return Map.of("id", service.create(form));
    }

    /** PATCH /nha-cung-cap/{id}: chủ shop sửa thông tin, ngừng hợp tác hoặc hợp tác lại. */
    @PatchMapping("/quan-tri/nha-cung-cap/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody UpdateSupplierRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }
}

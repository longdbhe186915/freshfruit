package com.group6.freshfruit.controller.catalog;

import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.catalog.SellingStatusRequest;
import com.group6.freshfruit.service.catalog.ProductService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** API sản phẩm và ảnh, gọi từ static/js/shop-owner/san-pham.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api")
class ProductController {

    private final ProductService service;

    ProductController(ProductService service) {
        this.service = service;
    }

    /** GET /loai-cay: các loại cây đang dùng. */
    @GetMapping("/quan-tri/loai-cay")
    Object plantTypes() {
        return service.plantTypes();
    }

    /** GET /mua: bốn mùa cố định để chọn ở form sản phẩm. */
    @GetMapping("/mua")
    Object seasons() {
        return List.of(Map.of("ma", "spring", "ten", "Xuân"), Map.of("ma", "summer", "ten", "Hạ"),
                Map.of("ma", "autumn", "ten", "Thu"), Map.of("ma", "winter", "ten", "Đông"));
    }

    /** GET /san-pham: danh sách sản phẩm cho bảng quản lý. */
    @GetMapping("/quan-tri/san-pham")
    Object list() {
        return service.list();
    }

    /** GET /san-pham/{id}: chi tiết một sản phẩm. */
    @GetMapping("/quan-tri/san-pham/{id}")
    Object get(@PathVariable Long id) {
        return service.get(id);
    }

    /** POST /san-pham: thêm sản phẩm (nháp, chưa bán), trả id mới. */
    @PostMapping("/quan-tri/san-pham")
    Object create(@Valid @RequestBody ProductRequest form) {
        return Map.of("id", service.save(null, form));
    }

    /** PUT /san-pham/{id}: sửa thông tin sản phẩm. */
    @PutMapping("/quan-tri/san-pham/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody ProductRequest form) {
        service.save(id, form);
        return Map.of("ok", true);
    }

    /** DELETE /san-pham/{id}: xóa sản phẩm chưa có biến thể. */
    @DeleteMapping("/quan-tri/san-pham/{id}")
    Object delete(@PathVariable Long id) {
        service.delete(id);
        return Map.of("ok", true);
    }

    /** PATCH /san-pham/{id}/trang-thai: bật hoặc tắt bán. */
    @PatchMapping("/quan-tri/san-pham/{id}/trang-thai")
    Object setSelling(@PathVariable Long id, @Valid @RequestBody SellingStatusRequest form) {
        service.setSelling(id, form.dang_ban());
        return Map.of("ok", true);
    }

    /** POST /san-pham/{id}/anh: tải ảnh lên, thay ảnh cũ. */
    @PostMapping("/quan-tri/san-pham/{id}/anh")
    Object addImage(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        service.addImage(id, file);
        return Map.of("ok", true);
    }

    /** PATCH /san-pham/{id}/anh/{imageId}: đặt ảnh đại diện. */
    @PatchMapping("/quan-tri/san-pham/{id}/anh/{imageId}")
    Object setPrimaryImage(@PathVariable Long id, @PathVariable Long imageId) {
        service.setPrimaryImage(id, imageId);
        return Map.of("ok", true);
    }

    /** DELETE /san-pham/{id}/anh/{imageId}: xóa một ảnh. */
    @DeleteMapping("/quan-tri/san-pham/{id}/anh/{imageId}")
    Object deleteImage(@PathVariable Long id, @PathVariable Long imageId) {
        service.deleteImage(id, imageId);
        return Map.of("ok", true);
    }
}

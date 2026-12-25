package com.group6.freshfruit.controller.catalog;

import com.group6.freshfruit.dto.catalog.UpdateCategoryRequest;
import com.group6.freshfruit.dto.catalog.AddCategoryRequest;
import com.group6.freshfruit.service.catalog.CategoryService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API danh mục, gọi từ static/js/shop-owner/danh-muc.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api")
class CategoryController {

    private final CategoryService service;

    CategoryController(CategoryService service) {
        this.service = service;
    }

    /** GET /danh-muc: danh sách danh mục kèm số sản phẩm. */
    @GetMapping("/quan-tri/danh-muc")
    Object list() {
        return service.list();
    }

    /** POST /danh-muc: thêm danh mục, trả id mới. */
    @PostMapping("/quan-tri/danh-muc")
    Object create(@Valid @RequestBody AddCategoryRequest form) {
        return Map.of("id", service.create(form.ten().trim(), form.mo_ta()));
    }

    /** DELETE /danh-muc/{id}: xóa danh mục chưa có sản phẩm. */
    @DeleteMapping("/quan-tri/danh-muc/{id}")
    Object delete(@PathVariable Long id) {
        service.delete(id);
        return Map.of("ok", true);
    }

    /** PATCH /danh-muc/{id}: sửa tên, mô tả, thứ tự, ẩn hoặc hiện. */
    @PatchMapping("/quan-tri/danh-muc/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody UpdateCategoryRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }
}

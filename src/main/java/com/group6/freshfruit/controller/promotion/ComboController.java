package com.group6.freshfruit.controller.promotion;

import com.group6.freshfruit.dto.promotion.ComboRequest;
import com.group6.freshfruit.service.promotion.ComboService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

/**
 * API combo phía shop, gọi từ static/js/shop-owner/combo.js.
 * Quyền: `/api/quan-tri/**` chỉ `ROLE_SHOP_OWNER` (config/SecurityConfig).
 */
@RestController
@RequestMapping("/api/quan-tri/combo")
class ComboController {

    private final ComboService service;

    ComboController(ComboService service) {
        this.service = service;
    }

    @GetMapping
    Object list(@RequestParam(required = false) String trangThai, @RequestParam(required = false) String tuKhoa) {
        return service.list(trangThai, tuKhoa);
    }

    /** Biến thể đang bán để chọn thành phần; đặt trước `/{id}` để không bị hiểu là id. */
    @GetMapping("/bien-the")
    Object variants() {
        return service.bienThe();
    }

    @GetMapping("/{id}")
    Object detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Object create(@Valid @RequestBody ComboRequest form) {
        return Map.of("id", service.create(form));
    }

    @PutMapping("/{id}")
    Object update(@PathVariable long id, @Valid @RequestBody ComboRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/anh")
    Object addImage(@PathVariable long id, @RequestParam("file") MultipartFile file) {
        service.addImage(id, file);
        return Map.of("ok", true);
    }

    /** `{"trang_thai": "active" | "inactive"}`. */
    @PatchMapping("/{id}/trang-thai")
    Object changeStatus(@PathVariable long id, @RequestBody Map<String, String> body) {
        service.doiTrangThai(id, body.get("trang_thai"));
        return Map.of("ok", true);
    }
}

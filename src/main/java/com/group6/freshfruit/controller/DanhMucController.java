package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.SuaDanhMucRequest;
import com.group6.freshfruit.dto.ThemDanhMucRequest;
import com.group6.freshfruit.service.DanhMucService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API danh mục, gọi từ static/js/shop-owner/danh-muc.js. Quyền kiểm ở config/BaoMatConfig. */
@RestController
@RequestMapping("/api")
class DanhMucController {

    private final DanhMucService service;

    DanhMucController(DanhMucService service) {
        this.service = service;
    }

    @GetMapping("/quan-tri/danh-muc")
    Object list() {
        return service.list();
    }

    @PostMapping("/quan-tri/danh-muc")
    Object create(@Valid @RequestBody ThemDanhMucRequest form) {
        return Map.of("id", service.create(form.ten().trim(), form.mo_ta()));
    }

    @PatchMapping("/quan-tri/danh-muc/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody SuaDanhMucRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }
}

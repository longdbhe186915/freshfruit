package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.SuaNhaCungCapRequest;
import com.group6.freshfruit.dto.ThemNhaCungCapRequest;
import com.group6.freshfruit.service.NhaCungCapService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API nhà cung cấp, gọi từ static/js/shop-owner/nha-cung-cap.js. Quyền kiểm ở config/BaoMatConfig. */
@RestController
@RequestMapping("/api")
class NhaCungCapController {

    private final NhaCungCapService service;

    NhaCungCapController(NhaCungCapService service) {
        this.service = service;
    }

    @GetMapping("/quan-tri/nha-cung-cap")
    Object list() {
        return service.list();
    }

    @PostMapping("/quan-tri/nha-cung-cap")
    Object create(@Valid @RequestBody ThemNhaCungCapRequest form) {
        return Map.of("id", service.create(form));
    }

    @PatchMapping("/quan-tri/nha-cung-cap/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody SuaNhaCungCapRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }
}

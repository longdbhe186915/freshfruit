package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.GiaRequest;
import com.group6.freshfruit.dto.TrangThaiBanRequest;
import com.group6.freshfruit.dto.BienTheRequest;
import com.group6.freshfruit.service.BienTheService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** API biến thể và giá, gọi từ static/js/shop-owner/bien-the.js. Quyền kiểm ở config/BaoMatConfig. */
@RestController
@RequestMapping("/api")
class BienTheController {

    private final BienTheService service;

    BienTheController(BienTheService service) {
        this.service = service;
    }

    @GetMapping("/quan-tri/don-vi-can")
    Object units() {
        return service.units();
    }

    @GetMapping("/quan-tri/bien-the")
    Object list(@RequestParam("san_pham_id") Long productId) {
        return service.list(productId);
    }

    @PostMapping("/quan-tri/bien-the")
    Object create(@Valid @RequestBody BienTheRequest form) {
        return Map.of("id", service.create(form.san_pham_id(), form.so_luong(), form.don_vi()));
    }

    @PutMapping("/quan-tri/bien-the/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody BienTheRequest form) {
        service.update(id, form.so_luong(), form.don_vi());
        return Map.of("ok", true);
    }

    @PatchMapping("/quan-tri/bien-the/{id}/trang-thai")
    Object setSelling(@PathVariable Long id, @Valid @RequestBody TrangThaiBanRequest form) {
        service.setSelling(id, form.dang_ban());
        return Map.of("ok", true);
    }

    @GetMapping("/quan-tri/gia")
    Object priceHistory(@RequestParam("san_pham_id") Long productId) {
        return service.priceHistory(productId);
    }

    @PostMapping("/quan-tri/gia")
    Object setPrice(@Valid @RequestBody GiaRequest form, Principal user) {
        service.setPrice(form.sku_id(), form.gia(), user.getName());
        return Map.of("ok", true);
    }
}

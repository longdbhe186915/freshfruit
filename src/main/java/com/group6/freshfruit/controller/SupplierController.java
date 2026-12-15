package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.UpdateSupplierRequest;
import com.group6.freshfruit.dto.AddSupplierRequest;
import com.group6.freshfruit.service.SupplierService;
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

    @GetMapping("/quan-tri/nha-cung-cap")
    Object list() {
        return service.list();
    }

    @GetMapping("/quan-tri/nha-cung-cap/{id}/phieu-mua")
    Object receipts(@PathVariable Long id) {
        return service.receiptsOf(id);
    }

    @PostMapping("/quan-tri/nha-cung-cap")
    Object create(@Valid @RequestBody AddSupplierRequest form) {
        return Map.of("id", service.create(form));
    }

    @PatchMapping("/quan-tri/nha-cung-cap/{id}")
    Object update(@PathVariable Long id, @Valid @RequestBody UpdateSupplierRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }
}

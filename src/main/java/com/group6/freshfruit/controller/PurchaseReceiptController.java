package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.LineCheckRequest;
import com.group6.freshfruit.dto.PurchaseReceiptRequest;
import com.group6.freshfruit.service.PurchaseReceiptService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API phiếu mua, gọi từ static/js/staff/nhap-hang.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri/phieu-mua")
class PurchaseReceiptController {

    private final PurchaseReceiptService service;

    PurchaseReceiptController(PurchaseReceiptService service) {
        this.service = service;
    }

    @GetMapping
    Object list() {
        return service.list();
    }

    @GetMapping("/{id}")
    Object get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    Object create(@Valid @RequestBody PurchaseReceiptRequest form, Principal user) {
        return Map.of("id", service.create(form, user.getName()));
    }

    @PatchMapping("/dong/{lineId}")
    Object check(@PathVariable Long lineId, @Valid @RequestBody LineCheckRequest form, Principal user) {
        service.check(lineId, form, user.getName());
        return Map.of("ok", true);
    }
}

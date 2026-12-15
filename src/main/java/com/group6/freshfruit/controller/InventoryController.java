package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.StockSlipRequest;
import com.group6.freshfruit.service.InventoryService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API tồn kho và phiếu kho, gọi từ shared/ton-kho.js, staff/phieu-kho.js, staff/tong-quan.js. Quyền kiểm ở config/SecurityConfig. */
@RestController
@RequestMapping("/api/quan-tri")
class InventoryController {

    private final InventoryService service;

    InventoryController(InventoryService service) {
        this.service = service;
    }

    @GetMapping("/ton-kho")
    Object stock() {
        return service.stock();
    }

    @GetMapping("/ton-kho/tong-quan")
    Object overview() {
        return service.overview();
    }

    @GetMapping("/phieu-kho")
    Object docs() {
        return service.docs();
    }

    @GetMapping("/phieu-kho/{id}")
    Object doc(@PathVariable Long id) {
        return service.doc(id);
    }

    @PostMapping("/phieu-kho")
    Object create(@Valid @RequestBody StockSlipRequest form, Principal user) {
        return service.create(form, user.getName());
    }
}

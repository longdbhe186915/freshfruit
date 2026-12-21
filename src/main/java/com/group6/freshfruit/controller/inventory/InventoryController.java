package com.group6.freshfruit.controller.inventory;

import com.group6.freshfruit.dto.inventory.LowStockRequest;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.service.inventory.InventoryService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

    @GetMapping("/ton-kho/san-pham")
    Object productStock() {
        return service.productStock();
    }

    @GetMapping("/ton-kho/san-pham/{id}/chi-tiet")
    Object productDetail(@PathVariable Long id, Authentication auth) {
        return service.productDetail(id, auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SHOP_OWNER")));
    }

    @PutMapping("/ton-kho/san-pham/{id}/nguong")
    Object setLowStock(@PathVariable Long id, @Valid @RequestBody LowStockRequest form) {
        service.setLowStock(id, form);
        return Map.of("ok", true);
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

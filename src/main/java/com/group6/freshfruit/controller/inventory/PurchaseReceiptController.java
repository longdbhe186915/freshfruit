package com.group6.freshfruit.controller.inventory;

import com.group6.freshfruit.dto.inventory.ContractLinkRequest;
import com.group6.freshfruit.dto.order.LineCheckRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
import com.group6.freshfruit.service.inventory.PurchaseReceiptService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API phiếu mua, gọi từ static/js/shared/nhap-hang.js. Chủ shop lập phiếu và ghi link, nhân viên kho kiểm; quyền kiểm ở config/SecurityConfig. */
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

    @PutMapping("/{id}/chung-tu")
    Object saveContractLink(@PathVariable Long id, @Valid @RequestBody ContractLinkRequest form) {
        var url = service.saveContractLink(id, form.url());
        return url == null ? Map.of() : Map.of("hop_dong_url", url);
    }

    @PatchMapping("/dong/{lineId}")
    Object check(@PathVariable Long lineId, @Valid @RequestBody LineCheckRequest form, Principal user) {
        service.check(lineId, form, user.getName());
        return Map.of("ok", true);
    }
}

package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.AssignRequest;
import com.group6.freshfruit.dto.StockOutRequest;
import com.group6.freshfruit.service.DeliveryService;
import com.group6.freshfruit.service.StockOutService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API xuất kho và giao hàng. Nhân viên kho dùng /api/quan-tri/*, nhân viên giao hàng dùng /api/giao-hang/*; quyền ở config/SecurityConfig. */
@RestController
class DeliveryController {

    private final StockOutService export;
    private final DeliveryService delivery;

    DeliveryController(StockOutService export, DeliveryService delivery) {
        this.export = export;
        this.delivery = delivery;
    }

    // ----- Nhân viên kho -----

    @GetMapping("/api/quan-tri/hang-doi-xuat")
    Object queue() {
        return export.queue();
    }

    @GetMapping("/api/quan-tri/don-hang/{id}/phieu-nhat")
    Object pickList(@PathVariable Long id) {
        return export.pickList(id);
    }

    @PostMapping("/api/quan-tri/don-hang/{id}/xuat-kho")
    Object export(@PathVariable Long id, @Valid @RequestBody StockOutRequest form, Principal user) {
        return Map.of("van_don_id", export.export(id, form, user.getName()));
    }

    @GetMapping("/api/quan-tri/van-don")
    Object shipments(@RequestParam(value = "trangThai", required = false) String status) {
        return delivery.all(status);
    }

    @GetMapping("/api/quan-tri/nhan-vien-giao-hang")
    Object deliveryStaff() {
        return delivery.deliveryStaff();
    }

    @PostMapping("/api/quan-tri/van-don/{id}/phan-cong")
    Object assign(@PathVariable Long id, @Valid @RequestBody AssignRequest form) {
        delivery.assign(id, form.nhan_vien_id());
        return Map.of("ok", true);
    }

    // ----- Nhân viên giao hàng -----

    @GetMapping("/api/giao-hang")
    Object mine(Principal user) {
        return delivery.mine(user.getName());
    }

    @PostMapping("/api/giao-hang/{id}/bat-dau")
    Object start(@PathVariable Long id, Principal user) {
        delivery.start(id, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/giao-hang/{id}/hoan-tat")
    Object finish(@PathVariable Long id, @Valid @RequestBody CompleteDeliveryRequest form, Principal user) {
        delivery.finish(id, form, user.getName());
        return Map.of("ok", true);
    }

    @PostMapping("/api/giao-hang/anh")
    Object proof(@RequestParam("file") MultipartFile file) {
        return Map.of("url", delivery.saveProof(file));
    }
}

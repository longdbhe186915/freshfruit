package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.StoreHoursRequest;
import com.group6.freshfruit.service.StoreHours;
import com.group6.freshfruit.service.StoreHoursService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API giờ mở cửa, gọi từ static/js/shop-owner/cau-hinh-ban-hang.js.
 * Quyền: chỉ `ROLE_SHOP_OWNER`, cả GET (khai báo ở config/SecurityConfig).
 */
@RestController
@RequestMapping("/api/quan-tri/cau-hinh/gio-mo-cua")
class StoreHoursController {

    private final StoreHoursService service;

    StoreHoursController(StoreHoursService service) {
        this.service = service;
    }

    /** `{gio_mo, gio_dong}` dạng `HH:mm`. */
    @GetMapping
    Map<String, String> doc() {
        return json(service.doc());
    }

    /** Lưu rồi trả giá trị đọc lại từ DB. Sai định dạng hoặc mở không trước đóng: 400 kèm `field`. */
    @PutMapping
    Map<String, String> luu(@RequestBody StoreHoursRequest form) {
        return json(service.luu(form.gio_mo(), form.gio_dong()));
    }

    private static Map<String, String> json(StoreHours gio) {
        return Map.of("gio_mo", gio.mo().toString(), "gio_dong", gio.dong().toString());
    }
}

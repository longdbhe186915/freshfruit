package com.group6.freshfruit.controller.promotion;

import com.group6.freshfruit.dto.promotion.CampaignRequest;
import com.group6.freshfruit.service.promotion.CampaignService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** API chiến dịch phía shop, gọi từ static/js/shop-owner/chien-dich.js. Quyền: `ROLE_SHOP_OWNER`. */
@RestController
@RequestMapping("/api/quan-tri/chien-dich")
class CampaignController {

    private final CampaignService service;

    CampaignController(CampaignService service) {
        this.service = service;
    }

    @GetMapping
    Object list(@RequestParam(required = false) String trangThai, @RequestParam(required = false) String tuKhoa) {
        return service.list(trangThai, tuKhoa);
    }

    /** Sản phẩm đang bán để chọn; đứng trước `/{id}`. */
    @GetMapping("/san-pham")
    Object products() {
        return service.sanPham();
    }

    @GetMapping("/{id}")
    Object detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Object create(@Valid @RequestBody CampaignRequest form) {
        return Map.of("id", service.create(form));
    }

    @PutMapping("/{id}")
    Object update(@PathVariable long id, @Valid @RequestBody CampaignRequest form) {
        service.update(id, form);
        return Map.of("ok", true);
    }

    /** `{"trang_thai": "draft" | "active" | "ended"}`. */
    @PatchMapping("/{id}/trang-thai")
    Object changeStatus(@PathVariable long id, @RequestBody Map<String, String> body) {
        service.doiTrangThai(id, body.get("trang_thai"));
        return Map.of("ok", true);
    }
}

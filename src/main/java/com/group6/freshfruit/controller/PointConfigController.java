package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.PointRuleRequest;
import com.group6.freshfruit.service.PointConfigService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API cấu hình điểm, gọi từ static/js/shop-owner/cau-hinh-diem.js.
 * Quyền: `ROLE_SHOP_OWNER` (màn cấu hình của chủ shop). Khai báo ở config/SecurityConfig, không tắt CSRF.
 */
@RestController
@RequestMapping("/api/quan-tri/quy-tac-diem")
class PointConfigController {

    private final PointConfigService service;

    PointConfigController(PointConfigService service) {
        this.service = service;
    }

    /** `{diemMoiVnd, vndMoiDiem, tranPhanTram}` — thiếu cấu hình trong DB thì trả mặc định. */
    @GetMapping
    Object doc() {
        var rule = service.doc();
        return Map.of("diemMoiVnd", rule.diemMoiVnd(), "vndMoiDiem", rule.vndMoiDiem(),
                "tranPhanTram", rule.tranPhanTram());
    }

    /** Ghi cả ba quy tắc; trả lại giá trị đã đọc từ DB sau khi ghi. */
    @PutMapping
    Object luu(@Valid @RequestBody PointRuleRequest form) {
        var rule = service.luu(form);
        return Map.of("diemMoiVnd", rule.diemMoiVnd(), "vndMoiDiem", rule.vndMoiDiem(),
                "tranPhanTram", rule.tranPhanTram());
    }
}

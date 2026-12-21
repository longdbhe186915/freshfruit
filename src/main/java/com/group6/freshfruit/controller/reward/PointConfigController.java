package com.group6.freshfruit.controller.reward;

import com.group6.freshfruit.dto.reward.PointRuleRequest;
import com.group6.freshfruit.repository.reward.PointConfigRepository;
import com.group6.freshfruit.service.reward.PointConfigService;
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
public class PointConfigController {

    private final PointConfigService service;

    PointConfigController(PointConfigService service) {
        this.service = service;
    }

    /** Trả ba quy tắc điểm và bốn hạng; khóa chưa khởi tạo dùng mặc định. */
    @GetMapping
    Object doc() {
        return body(service.doc());
    }

    /** Ghi quy tắc điểm và hạng nguyên tử; trả lại giá trị đã đọc từ DB sau khi ghi. */
    @PutMapping
    Object luu(@Valid @RequestBody PointRuleRequest form) {
        return body(service.luu(form));
    }

    private static Object body(PointConfigRepository.QuyTacDiem rule) {
        return Map.of("diemMoiVnd", rule.diemMoiVnd(), "vndMoiDiem", rule.vndMoiDiem(),
                "tranPhanTram", rule.tranPhanTram(), "hangThanhVien", rule.hangThanhVien());
    }
}

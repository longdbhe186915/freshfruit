package com.group6.freshfruit.controller.promotion;

import com.group6.freshfruit.service.promotion.ComboService;
import com.group6.freshfruit.service.promotion.ComboService.PublicCombo;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * API combo cho khách chưa đăng nhập xem ở trang sản phẩm.
 * Chỉ trả combo đang mở bán; không cho đặt hàng trực tiếp từ endpoint này.
 */
@RestController
class CustomerComboController {

    private final ComboService service;

    CustomerComboController(ComboService service) {
        this.service = service;
    }

    @GetMapping("/api/combo/cong-khai")
    List<PublicCombo> dangBan() {
        return service.dangBan();
    }

    @GetMapping("/api/combo/{id}")
    PublicCombo detail(@PathVariable long id) {
        return service.publicDetail(id);
    }
}

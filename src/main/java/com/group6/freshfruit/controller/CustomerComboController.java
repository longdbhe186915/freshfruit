package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.ComboDto;
import com.group6.freshfruit.service.ComboService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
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
    List<ComboDto> dangBan() {
        return service.dangBan();
    }
}

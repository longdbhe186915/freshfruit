package com.group6.freshfruit.controller.promotion;

import com.group6.freshfruit.service.promotion.VoucherService;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API voucher phía khách. Quyền: khách đã đăng nhập (anyRequest authenticated trong SecurityConfig).
 * JS: static/js/customer/kho-voucher.js, khối voucher ở templates/guest/product/*.html.
 */
@RestController
class CustomerVoucherController {

    private final VoucherService service;

    CustomerVoucherController(VoucherService service) {
        this.service = service;
    }

    /** Voucher công khai đang phát; kèm `da_luu` để nút đổi thành "Đã lưu". */
    @GetMapping("/api/voucher")
    Object dangPhat(Principal user) {
        long userId = service.userId(user.getName());
        return service.dangPhat(userId);
    }

    /**
     * Voucher công khai cho khách CHƯA đăng nhập xem ở trang sản phẩm (permitAll trong SecurityConfig).
     * Không có `da_luu` vì chưa biết người xem; bấm Lưu sẽ được đưa sang trang đăng nhập.
     */
    @GetMapping("/api/voucher/cong-khai")
    Object dangPhatCongKhai() {
        return service.dangPhatCongKhai();
    }

    @PostMapping("/api/voucher/{id}/luu")
    Object luu(@PathVariable long id, Principal user) {
        service.luu(service.userId(user.getName()), id);
        return Map.of("ok", true);
    }

    /** Inventory voucher cá nhân: đã lưu + voucher riêng được cấp. */
    @GetMapping("/api/ho-so/voucher")
    Object kho(Principal user) {
        return service.kho(service.userId(user.getName()));
    }
}

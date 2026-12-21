package com.group6.freshfruit.controller.account;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller mỏng cho màn của Admin và Shop Owner: chỉ render template.
 * Không có nghiệp vụ, dữ liệu do JavaScript mock ở phía trình duyệt.
 * Đặt trong package con để không đụng package của các thành viên khác.
 */
@Controller
public class AdminPageController {

    @GetMapping("/admin")
    String adminHome() {
        return "redirect:/admin/tai-khoan";
    }

    @GetMapping("/shop-owner/tong-quan")
    String dashboard() {
        return "shop-owner/report/tong-quan";
    }

    @GetMapping("/shop-owner/don-hang")
    String orders() {
        return "shop-owner/order/don-hang";
    }

    @GetMapping("/admin/khach-hang")
    String customers() {
        return "admin/account/khach-hang";
    }

    @GetMapping("/shop-owner/khuyen-mai")
    String promotions() {
        return "shop-owner/catalog/khuyen-mai";
    }

    @GetMapping("/shop-owner/voucher")
    String vouchers() {
        return "shop-owner/voucher/voucher";
    }

    @GetMapping("/shop-owner/doanh-thu")
    String reports() {
        return "shop-owner/report/doanh-thu";
    }
}

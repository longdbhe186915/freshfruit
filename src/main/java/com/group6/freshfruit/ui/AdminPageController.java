package com.group6.freshfruit.ui;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller mỏng cho khu vực Admin: chỉ render template.
 * Không có nghiệp vụ, dữ liệu do JavaScript mock ở phía trình duyệt.
 * Đặt trong package con để không đụng package của các thành viên khác.
 */
@Controller
public class AdminPageController {

    @GetMapping("/admin")
    String dashboard() {
        return "admin/dashboard";
    }

    @GetMapping("/admin/san-pham")
    String products() {
        return "admin/san-pham";
    }

    @GetMapping("/admin/danh-muc")
    String categories() {
        return "admin/danh-muc";
    }

    @GetMapping("/admin/don-hang")
    String orders() {
        return "staff/order/don-hang";
    }

    @GetMapping("/admin/khach-hang")
    String customers() {
        return "admin/khach-hang";
    }

    @GetMapping("/admin/kho")
    String inventory() {
        return "admin/kho";
    }

    @GetMapping("/admin/khuyen-mai")
    String promotions() {
        return "shop-owner/voucher/khuyen-mai";
    }

    @GetMapping("/admin/bao-cao")
    String reports() {
        return "shop-owner/report/doanh-thu";
    }
}

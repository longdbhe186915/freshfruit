package com.group6.freshfruit.ui;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Chỉ render giao diện demo; không đọc hoặc cập nhật dữ liệu nghiệp vụ. */
@Controller
public class NgocDemoController {
    @GetMapping("/admin/giao-hang")
    String deliveries() { return "admin/giao-hang"; }

    @GetMapping("/giao-hang")
    String assignedDeliveries() { return "shop/giao-hang"; }

    @GetMapping("/khieu-nai")
    String complaints() { return "shop/khieu-nai"; }

    @GetMapping("/admin/khieu-nai")
    String manageComplaints() { return "admin/khieu-nai"; }

    @GetMapping("/danh-gia")
    String reviews() { return "shop/danh-gia"; }

    @GetMapping("/admin/danh-gia")
    String manageReviews() { return "admin/danh-gia"; }
}

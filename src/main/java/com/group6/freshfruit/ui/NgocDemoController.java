package com.group6.freshfruit.ui;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Chỉ render giao diện demo; không đọc hoặc cập nhật dữ liệu nghiệp vụ. */
@Controller
public class NgocDemoController {
    @GetMapping("/admin/giao-hang")
    String deliveries() { return "staff/delivery/giao-hang"; }

    @GetMapping("/giao-hang")
    String assignedDeliveries() { return "field-staff/delivery/giao-hang"; }

    @GetMapping("/khieu-nai")
    String complaints() { return "customer/complaint/khieu-nai"; }

    @GetMapping("/admin/khieu-nai")
    String manageComplaints() { return "shop-owner/complaint/khieu-nai"; }

    @GetMapping("/danh-gia")
    String reviews() { return "customer/review/danh-gia"; }

    @GetMapping("/admin/danh-gia")
    String manageReviews() { return "shop-owner/review/danh-gia"; }
}

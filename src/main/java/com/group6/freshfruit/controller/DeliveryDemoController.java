package com.group6.freshfruit.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Chỉ render giao diện demo; không đọc hoặc cập nhật dữ liệu nghiệp vụ. */
@Controller
public class DeliveryDemoController {
    @GetMapping("/staff/giao-hang")
    String deliveries() { return "staff/delivery/giao-hang"; }

    @GetMapping("/shop-owner/giao-hang")
    String shopOwnerDeliveries() { return "shop-owner/delivery/giao-hang"; }

    @GetMapping("/shop-owner/hoan-tien")
    String refunds() { return "shop-owner/payment/hoan-tien"; }

    @GetMapping("/field-staff/giao-hang")
    String assignedDeliveries() { return "field-staff/delivery/giao-hang"; }

    @GetMapping("/khieu-nai")
    String complaints() { return "customer/complaint/khieu-nai"; }

    @GetMapping("/shop-owner/khieu-nai")
    String manageComplaints() { return "shop-owner/complaint/khieu-nai"; }

    @GetMapping("/danh-gia")
    String reviews() { return "customer/review/danh-gia"; }

    @GetMapping("/shop-owner/danh-gia")
    String manageReviews() { return "shop-owner/review/danh-gia"; }
}

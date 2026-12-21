package com.group6.freshfruit.controller.delivery;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Chỉ render giao diện demo; không đọc hoặc cập nhật dữ liệu nghiệp vụ. */
@Controller
public class DeliveryDemoController {
    @GetMapping("/staff/xuat-kho")
    String legacyExport(@RequestParam(required = false) Long don) {
        return "redirect:/staff/giao-hang" + (don == null ? "" : "?don=" + don);
    }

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

}

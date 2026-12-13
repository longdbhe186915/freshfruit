package com.group6.freshfruit.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Controller mỏng cho các trang đặt hàng, thanh toán, duyệt đơn (Long): chỉ render template.
 * Không có nghiệp vụ. Cổng giả lập và kết quả thanh toán gọi API thật (customer/*.js); ngoại lệ thanh toán vẫn là demo.
 * Các trang giỏ hàng, thanh toán, đơn hàng của tôi vẫn do TrangChuController trả về.
 */
@Controller
public class TrangDonHangController {

    @GetMapping("/dat-hang/thanh-cong")
    String orderPlaced() {
        return "customer/checkout/dat-hang-thanh-cong";
    }

    /** Cổng thanh toán giả lập: JS đọc /api/thanh-toan/ket-qua và báo kết quả qua /api/thanh-toan/gia-lap/{ma}. */
    @GetMapping("/thanh-toan/gia-lap")
    String paymentGateway() {
        return "customer/payment/cong-gia-lap";
    }

    @GetMapping("/thanh-toan/ket-qua")
    String paymentResult() {
        return "customer/payment/ket-qua-thanh-toan";
    }

    @GetMapping("/don-hang-cua-toi/{id}")
    String orderDetail(@PathVariable Long id, Model model) {
        model.addAttribute("orderId", id);
        return "customer/order/don-hang-chi-tiet";
    }

    @GetMapping("/shop-owner/ngoai-le-thanh-toan")
    String paymentExceptions() {
        return "shop-owner/payment/ngoai-le-thanh-toan";
    }
}

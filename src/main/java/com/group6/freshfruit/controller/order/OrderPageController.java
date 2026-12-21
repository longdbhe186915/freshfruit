package com.group6.freshfruit.controller.order;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Controller mỏng cho các trang đặt hàng, thanh toán, duyệt đơn (Long): chỉ render template.
 * Không có nghiệp vụ. Trang VNPay trả về (/thanh-toan/vnpay-tra-ve) nằm ở PaymentController vì phải gọi service.
 * Trang thanh toán VNPay và kết quả thanh toán gọi API thật (customer/*.js).
 * Màn "Ngoại lệ thanh toán" của chủ shop đã bỏ (ngoài phạm vi, SPEC feat-dat-hang mục 7): không còn route và mục menu.
 * Các trang giỏ hàng, thanh toán, đơn hàng của tôi vẫn do HomePageController trả về.
 */
@Controller
public class OrderPageController {

    @GetMapping("/dat-hang/thanh-cong")
    String orderPlaced() {
        return "customer/checkout/dat-hang-thanh-cong";
    }

    /**
     * Trang thanh toán VNPay (đếm ngược hạn, nút sang VNPay, nút giả lập thất bại).
     * JS đọc /api/thanh-toan/ket-qua, lấy URL VNPay qua POST /api/thanh-toan/vnpay/{ma}.
     */
    @GetMapping("/thanh-toan/vnpay")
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
}

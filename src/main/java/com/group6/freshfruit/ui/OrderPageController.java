package com.group6.freshfruit.ui;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Controller mỏng cho các trang đặt hàng, thanh toán, duyệt đơn (Long): chỉ render template.
 * Không có nghiệp vụ, dữ liệu do static/js/order.js mock ở phía trình duyệt.
 * Các trang giỏ hàng, thanh toán, đơn hàng của tôi vẫn do HomeController trả về.
 */
@Controller
public class OrderPageController {

    @GetMapping("/dat-hang/thanh-cong")
    String orderPlaced() {
        return "customer/checkout/dat-hang-thanh-cong";
    }

    @GetMapping("/thanh-toan/ket-qua")
    String paymentResult() {
        return "customer/payment/ket-qua-thanh-toan";
    }

    @GetMapping("/don-hang-cua-toi/{code}")
    String orderDetail(@PathVariable String code, Model model) {
        model.addAttribute("orderCode", code);
        return "customer/order/don-hang-chi-tiet";
    }

    @GetMapping("/shop-owner/ngoai-le-thanh-toan")
    String paymentExceptions() {
        return "shop-owner/payment/ngoai-le-thanh-toan";
    }

    @GetMapping("/admin/cau-hinh-ban-hang")
    String salesSettings() {
        return "admin/config/cau-hinh-ban-hang";
    }
}

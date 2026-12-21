package com.group6.freshfruit.controller.common;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Controller mỏng: chỉ trả về template cho các trang giao diện.
 * Không có nghiệp vụ, dữ liệu do JavaScript mock ở phía trình duyệt.
 */
@Controller
class HomePageController {

    @GetMapping("/")
    String home() {
        return "guest/home/index";
    }

    @GetMapping("/san-pham")
    String productList() {
        return "guest/product/san-pham";
    }

    @GetMapping("/san-pham/{id}")
    String productDetail(@PathVariable long id, Model model) {
        model.addAttribute("productId", id);
        return "guest/product/san-pham-chi-tiet";
    }

    @GetMapping("/combo/{id}")
    String comboDetail(@PathVariable long id, Model model) {
        model.addAttribute("comboId", id);
        return "guest/product/combo-chi-tiet";
    }

    @GetMapping("/gio-hang")
    String cart() {
        return "customer/cart/gio-hang";
    }

    @GetMapping("/thanh-toan")
    String checkout() {
        return "customer/checkout/thanh-toan";
    }

    @GetMapping("/don-hang-cua-toi")
    String myOrders() {
        return "customer/order/don-hang";
    }
}

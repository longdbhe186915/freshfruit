package com.group6.freshfruit;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Controller mỏng: chỉ trả về template cho các trang giao diện.
 * Không có nghiệp vụ, dữ liệu do JavaScript mock ở phía trình duyệt.
 */
@Controller
class HomeController {

    @GetMapping("/")
    String home() {
        return "index";
    }

    @GetMapping("/san-pham")
    String productList() {
        return "shop/san-pham";
    }

    @GetMapping("/san-pham/{id}")
    String productDetail(@PathVariable long id, Model model) {
        model.addAttribute("productId", id);
        return "shop/san-pham-chi-tiet";
    }

    @GetMapping("/gio-hang")
    String cart() {
        return "shop/gio-hang";
    }

    @GetMapping("/thanh-toan")
    String checkout() {
        return "shop/thanh-toan";
    }

    @GetMapping("/don-hang-cua-toi")
    String myOrders() {
        return "shop/don-hang";
    }
}

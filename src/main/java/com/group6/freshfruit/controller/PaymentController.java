package com.group6.freshfruit.controller;

import com.group6.freshfruit.dto.SimulatedPaymentResultRequest;
import com.group6.freshfruit.dto.CreatePaymentLinkRequest;
import com.group6.freshfruit.service.PaymentService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API thanh toán online giả lập (docs/api/CRMS-API.md, mục "Giỏ hàng, đặt hàng, thanh toán").
 * Quyền: khách đã đăng nhập; service chỉ cho chủ đơn (đơn người khác trả 404).
 */
@RestController
class PaymentController {

    private final PaymentService service;

    PaymentController(PaymentService service) {
        this.service = service;
    }

    /** `{don_hang_id}` -> `{ma_giao_dich, url}`; dùng cả khi trả lại. */
    @PostMapping("/api/thanh-toan/tao-link")
    Map<String, String> taoLink(@Valid @RequestBody CreatePaymentLinkRequest form, Principal user) {
        return service.taoLink(form.don_hang_id(), user.getName());
    }

    /** Cổng giả lập báo `{ket_qua: "thanh_cong" | "that_bai"}`; trả hành động đã làm. */
    @PostMapping("/api/thanh-toan/gia-lap/{ma}")
    Map<String, String> giaLap(@PathVariable String ma, @RequestBody SimulatedPaymentResultRequest form, Principal user) {
        return Map.of("hanh_dong", service.giaLap(ma, form.ket_qua(), user.getName()).name());
    }

    /** Chỉ đọc, không ghi DB. */
    @GetMapping("/api/thanh-toan/ket-qua")
    Map<String, Object> ketQua(@RequestParam String ma, Principal user) {
        return service.ketQua(ma, user.getName());
    }
}

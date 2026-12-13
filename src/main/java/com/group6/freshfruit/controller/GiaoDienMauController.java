package com.group6.freshfruit.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;


@Controller
public class GiaoDienMauController {

    @GetMapping("/quen-mat-khau")
    String forgotPassword() { return "guest/auth/quen-mat-khau"; }

    @GetMapping("/tai-khoan/ho-so")
    String profile() { return "customer/account/ho-so"; }

    @GetMapping("/kho-voucher")
    String voucherWallet() { return "customer/voucher/kho-voucher"; }

    @GetMapping("/diem-thuong")
    String loyalty() { return "customer/account/diem-thuong"; }

    @GetMapping("/thong-bao")
    String notifications() { return "customer/notification/danh-sach"; }

    @GetMapping("/thong-bao/chi-tiet")
    String notificationDetail() { return "customer/notification/chi-tiet"; }

    @GetMapping("/admin/thong-bao")
    String adminNotifications() { return "admin/notification/danh-sach"; }

    @GetMapping("/shop-owner/thong-bao")
    String shopOwnerNotifications() { return "shop-owner/notification/danh-sach"; }

    @GetMapping("/staff/thong-bao")
    String staffNotifications() { return "staff/notification/danh-sach"; }

    @GetMapping("/field-staff/thong-bao")
    String fieldStaffNotifications() { return "field-staff/notification/danh-sach"; }

    @GetMapping("/admin/tai-khoan")
    String accounts() { return "admin/account/tai-khoan"; }

}

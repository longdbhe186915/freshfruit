package com.group6.freshfruit.ui;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;


@Controller
public class MockUiController {

    @GetMapping("/dang-nhap")
    String login() { return "auth/dang-nhap"; }

    @GetMapping("/dang-ky")
    String register() { return "auth/dang-ky"; }

    @GetMapping("/quen-mat-khau")
    String forgotPassword() { return "auth/quen-mat-khau"; }

    @GetMapping("/tai-khoan/ho-so")
    String profile() { return "auth/ho-so"; }

    @GetMapping("/thong-bao")
    String notifications() { return "notification/danh-sach"; }

    @GetMapping("/thong-bao/chi-tiet")
    String notificationDetail() { return "notification/chi-tiet"; }

    @GetMapping("/admin/tai-khoan")
    String accounts() { return "admin/tai-khoan"; }

}

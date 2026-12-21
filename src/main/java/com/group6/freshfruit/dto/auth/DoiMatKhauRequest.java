package com.group6.freshfruit.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Đổi mật khẩu khi đã đăng nhập. */
public record DoiMatKhauRequest(
        @NotBlank(message = "Nhập mật khẩu hiện tại.") String mat_khau_cu,
        @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.") String mat_khau_moi,
        String xac_nhan) {}

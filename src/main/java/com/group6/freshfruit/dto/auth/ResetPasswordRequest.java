package com.group6.freshfruit.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Xác nhận OTP và đặt mật khẩu mới khi quên mật khẩu. */
public record ResetPasswordRequest(
        @NotBlank(message = "Nhập email.")
        @Email(message = "Email không hợp lệ.")
        @Size(max = 255, message = "Email quá dài.")
        String email,
        @NotBlank(message = "Nhập mã OTP.")
        @Pattern(regexp = "\\d{6}", message = "Mã OTP gồm 6 chữ số.")
        String ma_otp,
        @NotBlank(message = "Nhập mật khẩu mới.")
        @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.")
        String mat_khau_moi,
        @NotBlank(message = "Nhập lại mật khẩu mới.")
        String xac_nhan) {}

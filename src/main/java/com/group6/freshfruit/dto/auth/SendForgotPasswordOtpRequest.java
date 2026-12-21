package com.group6.freshfruit.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Gửi mã OTP quên mật khẩu về email. */
public record SendForgotPasswordOtpRequest(
        @NotBlank(message = "Nhập email.")
        @Email(message = "Email không hợp lệ.")
        @Size(max = 255, message = "Email quá dài.")
        String email) {}

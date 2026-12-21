package com.group6.freshfruit.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Dữ liệu form đăng ký. Tên thuộc tính trùng th:field trong guest/auth/dang-ky.html. */
public record RegisterForm(
        @NotBlank(message = "Nhập họ và tên.") @Size(max = 150, message = "Tối đa 150 ký tự.") String fullName,
        @NotBlank(message = "Nhập số điện thoại.") @Pattern(regexp = "^$|0\\d{9}", message = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0.") String phone,
        @NotBlank(message = "Nhập email.") @Email(message = "Email không hợp lệ.") @Size(max = 255, message = "Email quá dài.") String email,
        // BCrypt chỉ dùng 72 byte đầu nên giới hạn trên 72 ký tự.
        @NotBlank(message = "Nhập mật khẩu.") @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự.") String password,
        @NotBlank(message = "Nhập lại mật khẩu.") String confirmPassword) {
}

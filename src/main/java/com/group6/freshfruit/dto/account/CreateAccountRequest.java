package com.group6.freshfruit.dto.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Admin tạo tài khoản nhân viên/khách. Không nhận mật khẩu từ request: hệ thống tự sinh và gửi qua email.
 * Tên trường khớp JSON trong docs/api/CRMS-API.md mục "Quản trị tài khoản".
 */
public record CreateAccountRequest(
        @NotBlank(message = "Nhập họ và tên.") @Size(max = 150, message = "Tối đa 150 ký tự.") String hoTen,
        @NotBlank(message = "Nhập email.") @Email(message = "Email không hợp lệ.")
        @Size(max = 255, message = "Email quá dài.") String email,
        @NotBlank(message = "Nhập số điện thoại.")
        @Pattern(regexp = "0\\d{9,10}", message = "Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0.") String soDienThoai,
        @NotBlank(message = "Chọn vai trò.") String vaiTro) {}

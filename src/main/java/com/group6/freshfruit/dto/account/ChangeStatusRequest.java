package com.group6.freshfruit.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Khóa hoặc mở khóa tài khoản. `inactive` không đổi được qua đây — phải đi qua luồng đặt mật khẩu. */
public record ChangeStatusRequest(
        @NotBlank(message = "Chọn trạng thái.")
        @Pattern(regexp = "locked|active", message = "Chỉ nhận locked hoặc active.") String trangThai) {}

package com.group6.freshfruit.dto.account;

import jakarta.validation.constraints.NotBlank;

/** Đổi vai trò: chỉ nhận một role đang hoạt động, trừ `shop_owner` (có endpoint riêng). */
public record ChangeRoleRequest(@NotBlank(message = "Chọn vai trò.") String vaiTro) {}

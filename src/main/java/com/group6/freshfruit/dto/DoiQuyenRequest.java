package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;

/** Đổi vai trò: chỉ nhận một role đang hoạt động, trừ `shop_owner` (có endpoint riêng). */
public record DoiQuyenRequest(@NotBlank(message = "Chọn vai trò.") String vaiTro) {}

package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Thêm combo vào giỏ (cộng dồn nếu đã có). */
public record ThemVaoGioComboRequest(@NotNull(message = "Bắt buộc chọn hoặc nhập.") Long combo_id, @NotNull(message = "Bắt buộc chọn hoặc nhập.") @Min(value = 1, message = "Giá trị phải từ {value} trở lên.") Integer so_luong) {}

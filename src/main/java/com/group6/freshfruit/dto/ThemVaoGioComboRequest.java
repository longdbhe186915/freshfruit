package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Thêm combo vào giỏ (cộng dồn nếu đã có). */
public record ThemVaoGioComboRequest(@NotNull Long combo_id, @NotNull @Min(1) Integer so_luong) {}

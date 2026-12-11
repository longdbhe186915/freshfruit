package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Thêm một SKU vào giỏ (cộng dồn nếu đã có) hoặc đổi số lượng một dòng. */
public record DongGioHangRequest(Long sku_id, @NotNull @Min(1) Integer so_luong) {}

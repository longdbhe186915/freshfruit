package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Yêu cầu hoàn kho cho vận đơn giao thất bại; giữ snapshot số lần giao đang xác nhận. */
public record ReturnToStockRequest(@NotBlank @Size(max = 500) String ly_do, @NotNull @Positive Long lan_giao) {}

package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Giá nhập mỗi kg của lô thu hoạch (nhập một lần). */
public record CostPriceRequest(@NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "1", message = "Giá trị phải từ {value} trở lên.") @jakarta.validation.constraints.Digits(integer=13,fraction=2) BigDecimal gia_nhap_kg) {}

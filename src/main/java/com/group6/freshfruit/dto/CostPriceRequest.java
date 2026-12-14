package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Giá nhập mỗi kg của lô thu hoạch (nhập một lần). */
public record CostPriceRequest(@NotNull @DecimalMin("1") BigDecimal gia_nhap_kg) {}

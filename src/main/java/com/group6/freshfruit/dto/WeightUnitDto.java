package com.group6.freshfruit.dto;

import java.math.BigDecimal;

/** Đơn vị cân. */
public record WeightUnitDto(
        String ma,
        String ten,
        BigDecimal he_so) {}

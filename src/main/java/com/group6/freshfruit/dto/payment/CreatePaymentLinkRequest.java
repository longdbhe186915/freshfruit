package com.group6.freshfruit.dto.payment;

import jakarta.validation.constraints.NotNull;

/** Đơn cần tạo link thanh toán online. */
public record CreatePaymentLinkRequest(@NotNull Long don_hang_id) {}

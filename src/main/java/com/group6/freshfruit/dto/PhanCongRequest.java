package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotNull;

/** Giao một vận đơn cho nhân viên giao hàng. */
public record PhanCongRequest(@NotNull(message = "Bắt buộc chọn hoặc nhập.") Long nhan_vien_id) {}

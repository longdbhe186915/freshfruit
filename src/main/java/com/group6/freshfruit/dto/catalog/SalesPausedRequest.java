package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.NotNull;

/** Bật (true) hoặc tắt (false) tạm dừng bán một lô. */
public record SalesPausedRequest(@NotNull(message = "Bắt buộc chọn hoặc nhập.") Boolean tam_dung) {}

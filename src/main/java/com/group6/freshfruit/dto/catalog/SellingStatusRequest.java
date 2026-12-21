package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.NotNull;

/** Bật / tắt bán. */
public record SellingStatusRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Boolean dang_ban) {}

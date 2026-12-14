package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotNull;

/** Bật / tắt bán. */
public record TrangThaiBanRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Boolean dang_ban) {}

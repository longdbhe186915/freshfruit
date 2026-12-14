package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotNull;

/** Bật / tắt bán. */
public record SellingStatusRequest(
        @NotNull Boolean dang_ban) {}

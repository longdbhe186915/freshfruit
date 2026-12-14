package com.group6.freshfruit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Mã QR đã quét của từng lô trên phiếu nhặt. */
public record StockOutRequest(@NotEmpty @Valid List<Quet> quet) {

    public record Quet(@NotNull Long lo_id, @NotBlank String ma_qr) {}
}

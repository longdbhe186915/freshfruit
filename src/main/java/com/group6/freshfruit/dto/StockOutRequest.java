package com.group6.freshfruit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Mã QR đã quét của từng lô trên phiếu nhặt. */
public record StockOutRequest(@NotEmpty(message = "Không được để trống.") @Valid List<Quet> quet) {

    public record Quet(@NotNull(message = "Bắt buộc chọn hoặc nhập.") Long lo_id, @NotBlank(message = "Không được để trống.") String ma_qr) {}
}

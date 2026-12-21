package com.group6.freshfruit.dto.refund;
import jakarta.validation.constraints.*;
public record ConfirmRefundRequest(@NotBlank @Size(max=100) String ma_giao_dich,@NotBlank @Size(max=500) String bang_chung) {}

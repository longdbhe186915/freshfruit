package com.group6.freshfruit.dto.refund;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record ApproveRefundRequest(@NotNull @Positive Long don_id, @Positive Long khieu_nai_id,
        @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal so_tien, @NotBlank @Size(max=500) String ly_do) {}

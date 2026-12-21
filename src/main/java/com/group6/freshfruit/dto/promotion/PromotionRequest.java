package com.group6.freshfruit.dto.promotion;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PromotionRequest(
        @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal so_tien_giam,
        @NotNull LocalDateTime bat_dau, @NotNull LocalDateTime ket_thuc,
        @NotBlank(message = "Nhập tên khuyến mãi.") @Size(max = 100, message = "Tên khuyến mãi tối đa 100 ký tự.")
        String ten, String phien_ban) {

    public PromotionRequest {
        if (ten != null) ten = ten.strip();
    }

    public Promotion schedule(Long previousCampaign) {
        return new Promotion(so_tien_giam, bat_dau, ket_thuc, previousCampaign, ten, UUID.randomUUID().toString(), null);
    }
}

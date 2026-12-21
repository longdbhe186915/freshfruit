package com.group6.freshfruit.dto.promotion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PromotionEventRequest(
        @NotBlank @Size(max = 100) String ten,
        @NotNull LocalDateTime bat_dau, @NotNull LocalDateTime ket_thuc,
        @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal so_tien_giam,
        @NotEmpty List<@NotNull @Valid Item> bien_the, String phien_ban) {

    public PromotionEventRequest {
        if (ten != null) ten = ten.strip();
    }

    public record Item(@NotNull @Positive Long id,
                       @Positive @Digits(integer = 13, fraction = 0) BigDecimal so_tien_giam) {}

    public record Window(@NotNull LocalDateTime bat_dau, @NotNull LocalDateTime ket_thuc,
                         @NotBlank String phien_ban) {}

    public record Version(@NotBlank String phien_ban) {}
}

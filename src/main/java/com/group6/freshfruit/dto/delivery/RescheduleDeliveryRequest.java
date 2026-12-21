package com.group6.freshfruit.dto.delivery;

import java.time.Instant;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RescheduleDeliveryRequest(@NotNull Instant hen_lai_luc,
        @NotBlank @Size(max = 500) String ly_do, @NotNull @Positive Long lan_giao) {}

package com.group6.freshfruit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Kế hoạch mùa vụ. Tên trường khớp cột bảng crop_cycles và static/js/farm-owner/mua-vu.js. */
public record CropSeasonRequest(
        @NotNull Long greenhouse_id,
        @NotNull Long variety_id,
        @NotNull Long procedure_id,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal area_m2,
        @NotNull @Positive Integer planned_plants,
        @NotNull LocalDate start_date,
        @NotNull LocalDate expected_harvest_date) {
    public record NhieuNhaKinh(@NotEmpty List<@NotNull @Valid CropSeasonRequest> plans) {}
}

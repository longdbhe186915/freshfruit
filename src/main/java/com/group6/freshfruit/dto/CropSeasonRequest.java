package com.group6.freshfruit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.time.LocalDate;

/** Kế hoạch mùa vụ. Tên trường khớp cột bảng crop_cycles và static/js/farm-owner/mua-vu.js. */
public record CropSeasonRequest(
        @NotNull Long greenhouse_id,
        @NotNull Long variety_id,
        @NotNull Long procedure_id,
        @NotNull LocalDate start_date,
        @NotNull LocalDate expected_harvest_date,
        @NotNull @Valid FarmRequest.NguonGiong seed_source) {
    public record NhieuNhaKinh(@NotEmpty List<@NotNull @Valid CropSeasonRequest> plans) {}
}

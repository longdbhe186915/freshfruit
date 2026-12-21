package com.group6.freshfruit.dto.farm;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

/** Dữ liệu màn nhà kính, giống cây, quy trình gửi lên. Tên trường khớp cột DB và JS. */
public final class FarmRequest {

    private FarmRequest() {}

    public record NhaKinh(
            @Size(max = 40) String code,
            @NotBlank @Size(max = 150) String name,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 8, fraction = 2) BigDecimal area_m2,
            @Size(max = 1000) String description) {}

    public record TrangThaiNhaKinh(@NotNull @Pattern(regexp = "active|maintenance|inactive") String status_code) {}

    public record GiongCay(
            @NotNull @Positive @Digits(integer=6,fraction=4) BigDecimal density,
            @NotNull @Positive Integer expected_growth_days,
            @NotNull @Pattern(regexp="single|multiple") String harvest_type,
            @NotNull @Positive Long procedure_id, @Positive Long aftercare_procedure_id) {}

    public record TrangThaiGiong(@NotNull Boolean is_active) {}

    public record QuyTrinh(
            @NotNull @Pattern(regexp="initial|aftercare") String procedure_type,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 1000) String standards_note,
            @NotEmpty List<@Valid GiaiDoan> stages) {}

    public record GiaiDoan(
            @NotBlank @Size(max = 150) String name,
            @NotNull @Positive Integer expected_days,
            @Size(max = 1000) String watering_guide,
            @Size(max = 1000) String fertilizing_guide,
            @Size(max = 1000) String pest_guide,
            @Size(max = 1000) String environment_guide) {}
}

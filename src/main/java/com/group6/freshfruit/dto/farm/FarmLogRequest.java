package com.group6.freshfruit.dto.farm;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

/** Một bản ghi canh tác (nhật ký, tình trạng, sự cố, xử lý sự cố). Tên trường khớp bảng farm_records. */
public record FarmLogRequest(
        Long stage_id,
        @Size(max = 12) List<@NotBlank String> activities,
        @Size(max = 1000) String health_note,
        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal soil_moisture,
        @Size(max = 1000) String pest_note,
        @Size(max = 1000) String environment_note,
        @Size(max = 1000) String inputs_used,
        @Pattern(regexp = "handling|resolved|unrecoverable") String incident_status_code,
        @Size(max = 1900) String note,
        @Size(max = 10) List<@Pattern(regexp = "/uploads/[A-Za-z0-9._-]+") String> photos, @Size(max=16) String performed_at,
        @Positive Long cycle_stage_id) {
    public FarmLogRequest(Long stage, List<String> activities, String health, BigDecimal moisture, String pest,
                          String environment, String inputs, String status, String note, List<String> photos, String performed) {
        this(stage, activities, health, moisture, pest, environment, inputs, status, note, photos, performed, null);
    }

    public record Transition(@NotBlank @Pattern(regexp = "complete") String action, @Size(max=1000) String note) {}

    public record Dong(@NotNull Long cycle_id, @NotNull @jakarta.validation.Valid FarmLogRequest diary) {}
    public record Nhieu(@NotEmpty List<@NotNull @jakarta.validation.Valid Dong> entries) {}
}

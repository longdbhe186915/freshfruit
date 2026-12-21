package com.group6.freshfruit.dto.complaint;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record TaoKhieuNaiRequest(
        @NotNull @Positive Long don_id,
        @NotBlank @Size(max = 50) String ly_do,
        @NotBlank @Size(max = 2000) String mo_ta,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Dong> dong,
        @Size(max = 5) List<@NotBlank @Size(max = 500) String> anh) {
    public record Dong(@NotNull @Positive Long dong_don_id,
            @NotNull @DecimalMin("1") @Digits(integer = 9, fraction = 0) BigDecimal so_luong) {
        public Dong(Long id, int quantity) { this(id, BigDecimal.valueOf(quantity)); }
    }
}

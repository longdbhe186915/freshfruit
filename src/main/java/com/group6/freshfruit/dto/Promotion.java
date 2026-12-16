package com.group6.freshfruit.dto;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.util.TimeUtil;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

/** Một lịch theo SKU. Giờ nhập và lưu trong cấu hình là giờ Việt Nam. */
public record Promotion(
        @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal so_tien_giam,
        @NotNull LocalDateTime bat_dau,
        @NotNull LocalDateTime ket_thuc) {

    public Instant end() {
        return ket_thuc.atZone(TimeUtil.VN).toInstant();
    }

    public void validate(BigDecimal price, Instant now) {
        if (so_tien_giam.signum() <= 0 || so_tien_giam.compareTo(price) > 0 || so_tien_giam.stripTrailingZeros().scale() > 0)
            throw ApiException.invalid("so_tien_giam", "Nhập số đồng giảm lớn hơn 0 và không vượt giá gốc.");
        if (!ket_thuc.isAfter(bat_dau) || !end().isAfter(now))
            throw ApiException.invalid("ket_thuc", "Giờ kết thúc phải sau giờ bắt đầu và sau hiện tại.");
    }

    public boolean active(Instant now) {
        return !now.isBefore(bat_dau.atZone(TimeUtil.VN).toInstant()) && now.isBefore(end());
    }

    public BigDecimal price(BigDecimal original) {
        // Giá gốc có thể được shop điều chỉnh sau khi đặt lịch.
        return original.subtract(so_tien_giam).max(BigDecimal.ZERO);
    }
}

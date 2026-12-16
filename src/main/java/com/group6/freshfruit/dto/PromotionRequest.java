package com.group6.freshfruit.dto;

import com.group6.freshfruit.config.ApiException;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import tools.jackson.databind.JsonNode;

public record PromotionRequest(
        @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal so_tien_giam,
        @NotNull LocalDateTime bat_dau, @NotNull LocalDateTime ket_thuc, JsonNode chien_dich_id) {

    // Ứng dụng cũ bỏ qua trường này. Chỉ null tường minh mới gỡ sự kiện.
    public Promotion schedule(Long previousCampaign) {
        Long id = previousCampaign;
        if (chien_dich_id != null && !chien_dich_id.isMissingNode()) {
            if (chien_dich_id.isNull()) id = null;
            else if (chien_dich_id.isIntegralNumber() && chien_dich_id.canConvertToLong() && chien_dich_id.asLong() > 0)
                id = chien_dich_id.asLong();
            else throw ApiException.invalid("chien_dich_id", "Mã sự kiện phải là số nguyên dương.");
        }
        return new Promotion(so_tien_giam, bat_dau, ket_thuc, id);
    }
}

package com.group6.freshfruit.util;

import com.group6.freshfruit.dto.Promotion;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Tính giá bán tại thời điểm đọc. Không thay đổi lịch sử giá của shop. */
@Component
public class PromotionPricing {
    private final ObjectMapper json;
    private final Clock clock;

    public PromotionPricing(ObjectMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
    }

    public record Price(BigDecimal amount, BigDecimal original, Instant until, Promotion upcoming) {}

    public Instant now() { return clock.instant(); }

    public String encode(Promotion schedule) { return json.writeValueAsString(schedule); }

    public Promotion schedule(String value) {
        return value == null ? null : json.readValue(value, Promotion.class);
    }

    public Price quote(BigDecimal base, String value, Instant now) {
        var promo = schedule(value);
        if (base == null || base.signum() <= 0 || promo == null || !now.isBefore(promo.end()))
            return new Price(base, null, null, null);
        if (!promo.active(now)) return new Price(base, null, null, promo);
        return new Price(promo.price(base), base, promo.end(), null);
    }
}

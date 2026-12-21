package com.group6.freshfruit.util;

import com.group6.freshfruit.dto.promotion.Promotion;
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
        return schedule(value, now());
    }

    // Một SKU có thể có nhiều lịch nối tiếp. Ưu tiên lịch đang chạy rồi lịch gần nhất.
    private Promotion schedule(String value, Instant at) {
        if (value == null) return null;
        if (!value.startsWith("[")) return json.readValue(value, Promotion.class);
        Promotion next = null, last = null;
        for (var sale : json.readValue(value, Promotion[].class)) {
            if (sale.active(at)) return sale;
            if (at.isBefore(sale.start())) {
                if (next == null || sale.start().isBefore(next.start())) next = sale;
            } else if (last == null || sale.end().isAfter(last.end())) last = sale;
        }
        return next == null ? last : next;
    }

    public Price quote(BigDecimal base, String value, Instant now) {
        var promo = schedule(value, now);
        if (base == null || base.signum() <= 0 || promo == null || !now.isBefore(promo.end()))
            return new Price(base, null, null, null);
        if (!promo.active(now)) return new Price(base, null, null, promo);
        return new Price(promo.price(base), base, promo.end(), null);
    }
}

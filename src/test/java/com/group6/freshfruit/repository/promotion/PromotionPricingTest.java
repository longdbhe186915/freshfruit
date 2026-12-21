package com.group6.freshfruit.repository.promotion;

import static org.junit.jupiter.api.Assertions.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import com.group6.freshfruit.repository.cart.CartRepository;

class PromotionPricingTest {
    private final LocalDateTime from = LocalDateTime.of(2026, 12, 16, 23, 30);
    private final Clock clock = Clock.fixed(from.atZone(TimeUtil.VN).toInstant(), TimeUtil.VN);
    private final PromotionPricing pricing = new PromotionPricing(new JsonMapper(), clock);
    private final BigDecimal base = BigDecimal.valueOf(50000);
    private final Promotion offer = new Promotion(BigDecimal.valueOf(10000), from, from.plusHours(1));

    @Test
    void priceAppliesOnlyFromStartUntilEndInVietnam() {
        var raw = pricing.encode(offer);
        var start = clock.instant();
        assertEquals(offer, pricing.schedule(raw));
        assertEquals(base, pricing.quote(base, raw, start.minusMillis(1)).amount());
        assertEquals(offer, pricing.quote(base, raw, start.minusMillis(1)).upcoming());
        var price = pricing.quote(base, raw, start);
        assertNull(price.upcoming());
        assertNull(pricing.quote(base, raw, price.until()).upcoming());
        assertEquals(BigDecimal.valueOf(40000), price.amount());
        assertEquals(base, price.original());
        assertEquals(start.plusSeconds(3600), price.until());
        assertEquals(price, pricing.quote(base, raw, price.until().minusMillis(1)));
        assertEquals(base, pricing.quote(base, raw, price.until()).amount());
        assertNull(pricing.quote(base, raw, price.until()).original());
        assertEquals(base, pricing.quote(base, null, start).amount());
    }

    @Test
    void consecutiveEventsSwitchPricesAtTheBoundaryRegardlessOfRowOrder() {
        var next = new Promotion(BigDecimal.valueOf(5000), from.plusHours(1), from.plusHours(2));
        var raw = "[" + pricing.encode(next) + "," + pricing.encode(offer) + "]";
        assertEquals(offer, pricing.quote(base, raw, clock.instant().minusSeconds(1)).upcoming());
        assertEquals(BigDecimal.valueOf(40000), pricing.quote(base, raw, offer.end().minusMillis(1)).amount());
        assertEquals(BigDecimal.valueOf(45000), pricing.quote(base, raw, offer.end()).amount());
        assertEquals(base, pricing.quote(base, raw, next.end()).amount());
    }

    @Test
    void validatesMoneyAndWindowAndNeverProducesANegativePrice() {
        for (String amount : List.of("-1", "0", "0.5", "50001")) {
            var invalid = new Promotion(new BigDecimal(amount), from, from.plusHours(1));
            assertThrows(ApiException.class, () -> invalid.validate(base, clock.instant()));
        }
        var free = new Promotion(base, from, from.plusHours(1));
        free.validate(base, clock.instant());
        assertEquals(0, free.price(base).signum());
        assertEquals(0, free.price(BigDecimal.TEN).signum());
        assertThrows(ApiException.class, () -> offer.validate(base, offer.end()));
        assertThrows(ApiException.class, () -> new Promotion(BigDecimal.ONE, from, from)
                .validate(base, clock.instant().minusSeconds(1)));
    }

    @Test
    void cartKeepsPriceAtAddAndNeverDiscountsCombo() {
        var cart = new CartRepository(null, pricing);
        Map<String, Object> line = new HashMap<>(Map.of("gia_hien_tai", base, "gia_luc_them", base,
                "promotion", pricing.encode(offer)));
        var combo = new HashMap<>(line);
        combo.put("combo_id", 88L);
        cart.applyPromotions(List.of(line, combo));
        assertEquals(BigDecimal.valueOf(40000), line.get("gia_hien_tai"));
        assertEquals(base, line.get("gia_luc_them"));
        assertEquals(base, line.get("gia_goc"));
        assertEquals(offer.end(), line.get("ket_thuc_khuyen_mai"));
        assertEquals(base, combo.get("gia_hien_tai"));
        assertFalse(line.containsKey("promotion"));
    }
}

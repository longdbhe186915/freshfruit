package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.group6.freshfruit.repository.catalog.ProductVariantRepository.SellableLot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StorefrontStockTest {
    private static final LocalDate FIRST = LocalDate.of(2026, 12, 15);

    @Test
    void expiryComesFromFirstLotThatCanSupplyAPack() {
        var stock = StorefrontStock.variant(List.of(
                lot(1, 1, FIRST, 0, "0.5", "1"),
                lot(1, 2, FIRST.plusDays(2), 1, "2.5", "1")));
        assertEquals(3, stock.quantity());
        assertEquals(FIRST.plusDays(2), stock.expiry());
    }

    @Test
    void comboComponentsCannotUseTheSameRawStockTwice() {
        var required = new LinkedHashMap<Long, Integer>();
        required.put(1L, 1);
        required.put(2L, 1);
        var first = lot(1, 10, FIRST, 0, "1.5", "1");
        var second = lot(2, 10, FIRST, 0, "1.5", "1");
        var unavailable = StorefrontStock.combo(required, Map.of(1L, List.of(first), 2L, List.of(second)));
        assertEquals(0, unavailable.quantity());
        assertNull(unavailable.expiry());

        var restocked = StorefrontStock.combo(required, Map.of(1L, List.of(first),
                2L, List.of(second, lot(2, 11, FIRST.plusDays(1), 1, "0", "1"))));
        assertEquals(1, restocked.quantity());
        assertEquals(FIRST, restocked.expiry());
    }

    private static SellableLot lot(long variant, long id, LocalDate expiry, long packed, String raw, String kg) {
        return new SellableLot() {
            public long getVariantId() { return variant; }
            public long getLotId() { return id; }
            public LocalDate getExpiry() { return expiry; }
            public long getPacked() { return packed; }
            public BigDecimal getRawKg() { return new BigDecimal(raw); }
            public BigDecimal getPackKg() { return new BigDecimal(kg); }
        };
    }
}

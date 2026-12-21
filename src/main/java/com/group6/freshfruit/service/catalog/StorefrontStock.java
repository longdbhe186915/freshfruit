package com.group6.freshfruit.service.catalog;

import com.group6.freshfruit.repository.catalog.ProductVariantRepository.SellableLot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class StorefrontStock {
    public record Availability(long quantity, LocalDate expiry) {}

    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    public static Availability variant(List<SellableLot> lots) {
        long total = 0;
        LocalDate expiry = null;
        for (var lot : lots) {
            long quantity = lot.getPacked() + packs(lot.getRawKg(), lot.getPackKg());
            if (quantity <= 0) continue;
            total += quantity;
            expiry = earlier(expiry, lot.getExpiry());
        }
        return new Availability(total, expiry);
    }

    public static Availability combo(Map<Long, Integer> requirements, Map<Long, List<SellableLot>> stock) {
        if (requirements.isEmpty()) return new Availability(0, null);
        long high = requirements.entrySet().stream()
                .mapToLong(row -> variant(stock.getOrDefault(row.getKey(), List.of())).quantity() / row.getValue())
                .min().orElse(0);
        long low = 0;
        // shortcut: dùng thứ tự cấp lô FEFO của checkout; tối ưu cách chia kg thô nếu nghiệp vụ cấp lô thay đổi.
        while (low < high) {
            long mid = low + (high - low) / 2 + 1;
            if (allocate(requirements, stock, mid) == null) high = mid - 1;
            else low = mid;
        }
        return new Availability(low, low == 0 ? null : allocate(requirements, stock, 1));
    }

    private static LocalDate allocate(Map<Long, Integer> requirements, Map<Long, List<SellableLot>> stock, long count) {
        Map<Long, BigDecimal> rawByLot = new HashMap<>();
        LocalDate expiry = null;
        for (var item : requirements.entrySet()) {
            var lots = stock.getOrDefault(item.getKey(), List.of());
            long needed = item.getValue() * count;
            for (var lot : lots) {
                if (needed == 0) break;
                long packed = Math.min(needed, lot.getPacked());
                var raw = rawByLot.getOrDefault(lot.getLotId(), lot.getRawKg());
                long extra = Math.min(needed - packed, packs(raw, lot.getPackKg()));
                if (packed + extra == 0) continue;
                if (extra > 0) rawByLot.put(lot.getLotId(), raw.subtract(lot.getPackKg().multiply(BigDecimal.valueOf(extra))));
                needed -= packed + extra;
                expiry = earlier(expiry, lot.getExpiry());
            }
            if (needed != 0) return null;
        }
        return expiry;
    }

    private static long packs(BigDecimal raw, BigDecimal kg) {
        return kg.signum() > 0 ? raw.divideToIntegralValue(kg).longValue() : 0;
    }

    private static LocalDate earlier(LocalDate first, LocalDate second) {
        return first == null || second.isBefore(first) ? second : first;
    }
}

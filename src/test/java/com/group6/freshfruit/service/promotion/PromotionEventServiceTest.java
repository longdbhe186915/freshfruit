package com.group6.freshfruit.service.promotion;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.dto.promotion.PromotionEventRequest;
import com.group6.freshfruit.dto.promotion.PromotionEventRequest.Item;
import com.group6.freshfruit.dto.promotion.PromotionEventRequest.Window;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository.ScheduleRow;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.entity.catalog.Category;
import com.group6.freshfruit.entity.catalog.Product;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.entity.catalog.WeightUnit;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;

class PromotionEventServiceTest {
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 18, 10, 0);
    private final PromotionPricing pricing = new PromotionPricing(new JsonMapper(),
            Clock.fixed(now.atZone(TimeUtil.VN).toInstant(), TimeUtil.VN));
    private final VariantPriceRepository prices = mock(VariantPriceRepository.class);
    private final ProductVariantRepository variants = mock(ProductVariantRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PromotionEventService service = new PromotionEventService(users, variants, prices, pricing);
    private final BigDecimal common = BigDecimal.valueOf(5000);
    private final List<Long> ids = List.of(1L, 2L, 3L);
    private final List<ProductVariantRepository.SellableLot> lots = new ArrayList<>();
    private final List<VariantPriceRepository.CurrentPriceRow> current = new ArrayList<>();

    PromotionEventServiceTest() {
        when(users.shopIdOf("owner")).thenReturn(Optional.of(5L));
        when(prices.lockShop("owner")).thenReturn(Optional.of(5L));
        var rows = new ArrayList<ProductVariant>();
        for (long id : ids) {
            var v = mock(ProductVariant.class);
            var p = mock(Product.class);
            var c = mock(Category.class);
            var u = mock(WeightUnit.class);
            when(v.getProduct()).thenReturn(p);
            when(v.getUnit()).thenReturn(u);
            when(u.getCode()).thenReturn("kg");
            when(v.getQuantity()).thenReturn(BigDecimal.ONE);
            when(v.getId()).thenReturn(id);
            when(p.getId()).thenReturn(id == 3 ? 20L : 10L);
            when(p.getName()).thenReturn(id == 3 ? "Cam" : "Táo");
            when(p.getCategory()).thenReturn(c);
            when(p.isOnSale()).thenReturn(true);
            when(v.isOnSale()).thenReturn(true);
            when(c.isVisible()).thenReturn(true);
            rows.add(v);
            var row = mock(VariantPriceRepository.CurrentPriceRow.class);
            when(row.getVariantId()).thenReturn(id);
            when(row.getPrice()).thenReturn(BigDecimal.valueOf(50000));
            current.add(row);
            var lot = mock(ProductVariantRepository.SellableLot.class);
            when(lot.getVariantId()).thenReturn(id);
            when(lot.getExpiry()).thenReturn(now.toLocalDate().plusDays(1));
            when(lot.getPacked()).thenReturn(1L);
            when(lot.getPackKg()).thenReturn(BigDecimal.ONE);
            when(lot.getRawKg()).thenReturn(BigDecimal.ZERO);
            lots.add(lot);
        }
        when(variants.forShop(5L, null)).thenReturn(rows);
        when(prices.currentPrices(ids)).thenReturn(current);
        when(variants.sellableLots(ids, now.toLocalDate())).thenReturn(lots);
        when(prices.insertEventLine(eq(5L), anyString(), anyString())).thenReturn(1);
        when(prices.updateEventLine(eq(5L), anyString(), anyString())).thenReturn(1);
        when(prices.deleteEventLine(eq(5L), anyString())).thenReturn(1);
    }

    private ScheduleRow line(String key, long id, int start, int end) {
        var row = mock(ScheduleRow.class);
        when(row.getSettingKey()).thenReturn(key);
        when(row.getProductId()).thenReturn(id == 3 ? 20L : 10L);
        when(row.getVariantId()).thenReturn(id);
        when(row.getPromotion()).thenReturn(pricing.encode(new Promotion(common, now.plusHours(start),
                now.plusHours(end), null, "Tết", "v1", null)));
        return row;
    }

    private PromotionEventRequest form(int start, int end, Item... items) {
        return new PromotionEventRequest("Tết", now.plusHours(start), now.plusHours(end), common, List.of(items), "v1");
    }

    private static void rejected(int status, Runnable task) {
        assertEquals(status, assertThrows(ApiException.class, task::run).status().value());
    }

    @Test
    void oneEventUsesCommonAndCustomDiscountsAcrossProducts() {
        String event = service.save("owner", null, form(1, 2, new Item(1L, null),
                new Item(2L, BigDecimal.valueOf(8000)), new Item(3L, null)));
        var values = ArgumentCaptor.forClass(String.class);
        verify(prices, times(3)).insertEventLine(eq(5L), startsWith("promotion_event_" + event + "_"), values.capture());
        var sales = values.getAllValues().stream().map(pricing::schedule).toList();
        assertEquals(List.of(common, BigDecimal.valueOf(8000), common), sales.stream().map(Promotion::so_tien_giam).toList());
        assertEquals(1, sales.stream().map(Promotion::phien_ban).distinct().count());
        assertEquals(common, sales.get(1).so_tien_giam_chung());
    }

    @Test
    void siblingSkusAndOldSchedulesBlockOverlapButAllowTouchingWindows() {
        var schedules = List.of(line("promotion_variant_1", 1, 2, 4));
        when(prices.schedules(5L)).thenReturn(schedules);
        var sibling = new Item(2L, null);
        rejected(409, () -> service.save("owner", null, form(1, 3, sibling)));
        rejected(409, () -> service.save("owner", null, form(2, 4, sibling)));
        rejected(409, () -> service.save("owner", null, form(1, 5, sibling)));
        service.save("owner", null, form(1, 2, sibling));
        service.save("owner", null, form(4, 5, sibling));
        service.save("owner", null, form(2, 4, new Item(3L, null)));
        verify(prices, times(3)).insertEventLine(eq(5L), anyString(), anyString());
    }

    @Test
    void validatesAllLinesBeforeReplacingAnUpcomingEvent() {
        var first = new Item(1L, null);
        var schedules = List.of(line("promotion_event_a_1", 1, 1, 2));
        when(prices.schedules(5L)).thenReturn(schedules);
        rejected(400, () -> service.save("owner", "a", form(1, 3, first, first)));
        rejected(400, () -> service.save("owner", "a", form(1, 3, first, new Item(2L, BigDecimal.valueOf(50001)))));
        rejected(404, () -> service.save("owner", "a", form(1, 3, first, new Item(99L, null))));
        rejected(404, () -> service.save("other", null, form(1, 3, first)));
        lots.removeLast();
        rejected(409, () -> service.save("owner", "a", form(1, 3, first, new Item(3L, null))));
        verify(prices, never()).deleteEventLine(anyLong(), anyString());
        verify(prices, never()).insertEventLine(anyLong(), anyString(), anyString());
        assertEquals("a", service.save("owner", "a", form(1, 3, first)));
        verify(prices).deleteEventLine(5L, "promotion_event_a_1");
    }

    @Test
    void activeTimeEditChecksBothEndsAndKeepsPricesForAllLines() {
        var a = line("promotion_event_a_1", 1, -1, 1);
        var b = line("promotion_event_a_3", 3, -1, 1);
        var schedules = List.of(a, b, line("promotion_event_b_2", 2, 2, 4));
        when(prices.schedules(5L)).thenReturn(schedules);
        rejected(409, () -> service.reschedule("owner", "a", new Window(now, now.plusHours(3), "v1")));
        rejected(409, () -> service.reschedule("owner", "a", new Window(now, now.plusHours(1), "old")));
        rejected(400, () -> service.reschedule("owner", "a", new Window(now.plusMinutes(1), now.plusHours(1), "v1")));
        rejected(400, () -> service.reschedule("owner", "a", new Window(now.minusDays(1), now, "v1")));
        rejected(409, () -> service.remove("owner", "a", "v1"));
        rejected(409, () -> service.save("owner", "a", form(1, 2, new Item(3L, null))));
        var window = new Window(now.minusHours(2), now.plusHours(2), "v1");
        service.reschedule("owner", "a", window);
        var values = ArgumentCaptor.forClass(String.class);
        verify(prices, times(2)).updateEventLine(eq(5L), startsWith("promotion_event_a_"), values.capture());
        for (String raw : values.getAllValues()) {
            var sale = pricing.schedule(raw);
            assertEquals(window.bat_dau(), sale.bat_dau());
            assertEquals(window.ket_thuc(), sale.ket_thuc());
            assertEquals(common, sale.so_tien_giam());
            assertNotEquals("v1", sale.phien_ban());
        }
    }

    @Test
    void listsLivePricesAndHistoryAndLocksEndedEvents() {
        var running = line("promotion_event_a_1", 1, -1, 1);
        String raw = running.getPromotion();
        when(current.getFirst().getPromotion()).thenReturn(raw);
        var schedules = List.of(running, line("promotion_event_a_3", 3, -1, 1),
                line("promotion_history_1_60", 1, -4, -2), line("promotion_event_b_2", 2, -2, 0));
        when(prices.schedules(5L)).thenReturn(schedules);
        var page = service.list("owner");
        assertEquals(3, page.su_kien().size());
        assertEquals(2, page.su_kien().getFirst().bien_the().size());
        assertEquals(BigDecimal.valueOf(50000), page.bien_the().getFirst().gia_goc());
        assertEquals(BigDecimal.valueOf(45000), page.bien_the().getFirst().gia_dang_ban());
        rejected(409, () -> service.finish("owner", "b", "v1"));
        rejected(409, () -> service.remove("owner", "b", "v1"));
        rejected(409, () -> service.reschedule("owner", "b", new Window(now, now.plusDays(1), "v1")));
        rejected(409, () -> service.save("owner", "b", form(1, 2, new Item(2L, null))));
        service.finish("owner", "a", "v1");
        verify(prices, times(2)).updateEventLine(eq(5L), startsWith("promotion_event_a_"), anyString());
    }
}

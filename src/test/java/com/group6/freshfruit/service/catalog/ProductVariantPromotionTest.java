package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.dto.promotion.PromotionRequest;
import com.group6.freshfruit.entity.catalog.WeightUnit;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.inventory.CostCeilingRepository;
import com.group6.freshfruit.entity.catalog.Product;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class ProductVariantPromotionTest {
    private final ProductVariantRepository variants = mock(ProductVariantRepository.class);
    private final VariantPriceRepository prices = mock(VariantPriceRepository.class);
    private final UserRepository people = mock(UserRepository.class);
    private final ProductVariantRepository.SellableLot lot = mock(ProductVariantRepository.SellableLot.class);
    private final VariantPriceRepository.CurrentPriceRow row = mock(VariantPriceRepository.CurrentPriceRow.class);
    private final LocalDateTime start = LocalDateTime.of(2026, 12, 16, 12, 0);
    private final PromotionPricing pricing = new PromotionPricing(new JsonMapper(),
            Clock.fixed(start.atZone(TimeUtil.VN).toInstant(), TimeUtil.VN));
    private final ProductVariantService service = new ProductVariantService(variants, prices,
            null, null, mock(CartRepository.class), mock(CostCeilingRepository.class), people, pricing);
    private static final String OWNER = "owner@example.test";
    private final PromotionRequest offer = request("");

    ProductVariantPromotionTest() {
        var product = new Product();
        product.setShopId(1L);
        var variant = mock(ProductVariant.class);
        when(variant.getProduct()).thenReturn(product);
        when(variant.getId()).thenReturn(9L);
        when(variant.getUnit()).thenReturn(mock(WeightUnit.class));
        when(variants.forShop(1L, 1L)).thenReturn(List.of(variant));
        when(lot.getVariantId()).thenReturn(9L);
        when(lot.getPackKg()).thenReturn(BigDecimal.ONE);
        when(lot.getRawKg()).thenReturn(BigDecimal.ZERO);
        when(lot.getPacked()).thenReturn(1L);
        when(lot.getExpiry()).thenReturn(start.toLocalDate().plusDays(2));
        when(variants.sellableLots(List.of(9L), start.toLocalDate())).thenReturn(List.of(lot));
        when(prices.lockPromotion(1L, 9L)).thenReturn(Optional.of(row));
        when(prices.savePromotion(eq(1L), eq(9L), anyString())).thenReturn(1);
        when(prices.currentPrices(List.of(9L))).thenReturn(List.of(row));
        when(row.getVariantId()).thenReturn(9L);
        when(row.getPrice()).thenReturn(BigDecimal.valueOf(50000));
        when(people.shopIdOf(OWNER)).thenReturn(Optional.of(1L));
        when(prices.lockShop(OWNER)).thenReturn(Optional.of(1L));
    }

    @Test
    void editsAndDeletesFutureScheduleOnlyWithTheVersionSeen() {
        service.setPromotion(9L, offer, OWNER);
        var first = saved(1);
        assertEquals("Cuối tuần", first.ten());
        when(row.getPromotion()).thenReturn(pricing.encode(first));
        conflict(() -> service.setPromotion(9L, offer, OWNER));
        service.setPromotion(9L, request(",\"phien_ban\":\"" + first.phien_ban() + "\""), OWNER);
        var edited = saved(2);
        assertNotEquals(first.phien_ban(), edited.phien_ban());
        when(row.getPromotion()).thenReturn(pricing.encode(edited));
        conflict(() -> service.removePromotion(9L, first.phien_ban(), OWNER));
        conflict(() -> service.removePromotion(9L, null, OWNER));
        conflict(() -> service.endPromotion(9L, edited.phien_ban(), OWNER));
        when(prices.removePromotion(1L, 9L)).thenReturn(1);
        service.removePromotion(9L, edited.phien_ban(), OWNER);
        verify(prices).removePromotion(1L, 9L);
        verify(prices, never()).archivePromotion(anyLong(), anyLong());
    }

    private Promotion saved(int count) {
        var json = ArgumentCaptor.forClass(String.class);
        verify(prices, times(count)).savePromotion(eq(1L), eq(9L), json.capture());
        return pricing.schedule(json.getValue());
    }

    private static void conflict(org.junit.jupiter.api.function.Executable action) {
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, action).status());
    }

    @Test
    void missingScheduleOrMissingShopCannotBeChanged() {
        conflict(() -> service.removePromotion(9L, "v1", OWNER));
        conflict(() -> service.endPromotion(9L, "v1", OWNER));
        conflict(() -> service.setPromotion(9L, request(",\"phien_ban\":\"v1\""), OWNER));
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer, "unknown"));
        when(row.getPromotion()).thenReturn(pricing.encode(new Promotion(BigDecimal.ONE, start.plusHours(1), start.plusHours(2))));
        conflict(() -> service.removePromotion(9L, "legacy", OWNER));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
    }

    @Test
    void cannotMoveOrDeleteEvenAtExactStartOfLegacySchedule() {
        when(row.getPromotion()).thenReturn("""
                {"so_tien_giam":5000,"bat_dau":"2026-12-16T12:00","ket_thuc":"2026-12-16T15:00"}
                """);
        var listing = service.list(1L, true, OWNER).getFirst().khuyen_mai();
        assertEquals("legacy", listing.phien_ban());
        assertNull(service.list(1L, false, OWNER).getFirst().khuyen_mai());
        conflict(() -> service.setPromotion(9L, request(",\"phien_ban\":\"legacy\""), OWNER));
        conflict(() -> service.removePromotion(9L, "legacy", OWNER));
        verify(prices, never()).removePromotion(anyLong(), anyLong());
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
    }

    @Test
    void earlyEndKeepsOriginalDetailsAndStopsDiscountImmediately() {
        var running = new Promotion(BigDecimal.valueOf(5000), start.minusHours(1), start.plusHours(1),
                12L, "Nho", "v1", null);
        when(row.getPromotion()).thenReturn(pricing.encode(running));
        conflict(() -> service.endPromotion(9L, "stale", OWNER));
        service.endPromotion(9L, "v1", OWNER);
        var ended = saved(1);
        assertEquals(start, ended.ket_thuc());
        assertEquals(running.ket_thuc(), ended.ket_thuc_du_kien());
        assertEquals(running.ten(), ended.ten());
        assertEquals(running.chien_dich_id(), ended.chien_dich_id());
        assertNotEquals("v1", ended.phien_ban());
        var raw = pricing.encode(ended);
        assertEquals(BigDecimal.valueOf(45000), pricing.quote(row.getPrice(), raw, pricing.now().minusMillis(1)).amount());
        assertEquals(row.getPrice(), pricing.quote(row.getPrice(), raw, pricing.now()).amount());
        when(row.getPromotion()).thenReturn(raw);
        conflict(() -> service.endPromotion(9L, ended.phien_ban(), OWNER));
        conflict(() -> service.removePromotion(9L, ended.phien_ban(), OWNER));
    }

    @Test
    void archivesEndedScheduleBeforeCreatingTheNextOneAndRejectsLostWrites() {
        var ended = new Promotion(BigDecimal.ONE, start.minusDays(1), start, 12L);
        when(row.getPromotion()).thenReturn(pricing.encode(ended));
        var next = request(",\"phien_ban\":\"legacy\"");
        conflict(() -> service.setPromotion(9L, next, OWNER));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
        when(prices.archivePromotion(1L, 9L)).thenReturn(1);
        service.setPromotion(9L, next, OWNER);
        assertNull(saved(1).chien_dich_id());
        verify(prices, times(2)).archivePromotion(1L, 9L);
        when(prices.savePromotion(eq(1L), eq(9L), anyString())).thenReturn(0);
        conflict(() -> service.setPromotion(9L, next, OWNER));
    }

    @Test
    void rejectsMissingOrInsufficientPrice() {
        when(row.getPrice()).thenReturn(null, BigDecimal.valueOf(9999));
        conflict(() -> service.setPromotion(9L, offer, OWNER));
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer, OWNER));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
    }

    @Test
    void expiryRequiresSellableQuantityAndIncludesLastWarningDay() {
        var today = start.toLocalDate();
        when(lot.getPacked()).thenReturn(0L);
        when(lot.getRawKg()).thenReturn(new BigDecimal("0.5"));
        when(variants.expiryWarningDays(1L)).thenReturn(2);
        assertNull(service.list(1L, true, OWNER).getFirst().han_gan_nhat());
        when(lot.getPacked()).thenReturn(1L);
        assertNull(service.list(1L, false, OWNER).getFirst().han_gan_nhat());
        var result = service.list(1L, true, OWNER).getFirst();
        assertEquals(today.plusDays(2), result.han_gan_nhat());
        assertTrue(result.sap_het_han());
        when(lot.getExpiry()).thenReturn(today.plusDays(3));
        assertFalse(service.list(1L, true, OWNER).getFirst().sap_het_han());
    }

    private PromotionRequest request(String fields) {
        return new JsonMapper().readValue("""
                {"ten":" Cuối tuần ","so_tien_giam":10000,"bat_dau":"2026-12-16T12:30","ket_thuc":"2026-12-16T13:00"%s}
                """.formatted(fields), PromotionRequest.class);
    }

    @Test
    void noEligibleLotBlocksCreateEditAndReplacementButNotRemovalOrEarlyEnd() {
        when(variants.sellableLots(List.of(9L), start.toLocalDate())).thenReturn(List.of());
        conflict(() -> service.setPromotion(9L, offer, OWNER));
        var future = new Promotion(BigDecimal.ONE, start.plusHours(1), start.plusHours(2));
        var edit = request(",\"phien_ban\":\"legacy\"");
        when(row.getPromotion()).thenReturn(pricing.encode(future));
        conflict(() -> service.setPromotion(9L, edit, OWNER));
        when(prices.removePromotion(1L, 9L)).thenReturn(1);
        service.removePromotion(9L, "legacy", OWNER);
        verify(prices).removePromotion(1L, 9L);
        var ended = new Promotion(BigDecimal.ONE, start.minusHours(1), start);
        when(row.getPromotion()).thenReturn(pricing.encode(ended));
        conflict(() -> service.setPromotion(9L, edit, OWNER));
        verify(prices, never()).archivePromotion(anyLong(), anyLong());
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
        var running = new Promotion(BigDecimal.ONE, start, start.plusHours(1));
        when(row.getPromotion()).thenReturn(pricing.encode(running));
        service.endPromotion(9L, "legacy", OWNER);
        assertEquals(start, saved(1).ket_thuc());
    }

    @Test
    void rechecksStockAtSaveAndRequiresOneFullPack() {
        assertNotNull(service.list(1L, true, OWNER).getFirst().han_gan_nhat());
        when(lot.getPacked()).thenReturn(0L);
        when(lot.getRawKg()).thenReturn(new BigDecimal("0.99"));
        conflict(() -> service.setPromotion(9L, offer, OWNER));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
        when(lot.getRawKg()).thenReturn(BigDecimal.ONE);
        service.setPromotion(9L, offer, OWNER);
        assertEquals(offer.ten(), saved(1).ten());
    }

    @Test
    void editingLegacySchedulePreservesStoredCampaignWithoutSelectingOne() {
        var legacy = new Promotion(BigDecimal.ONE, start.plusHours(1), start.plusHours(2), 12L);
        when(row.getPromotion()).thenReturn(pricing.encode(legacy));
        service.setPromotion(9L, request(",\"phien_ban\":\"legacy\""), OWNER);
        assertEquals(12L, saved(1).chien_dich_id());
    }

    @Test
    void legacyEndpointCannotOverlapAnEventOnAnotherVariantOfTheProduct() {
        var other = mock(VariantPriceRepository.ScheduleRow.class);
        when(row.getProductId()).thenReturn(3L);
        when(other.getProductId()).thenReturn(3L);
        when(other.getSettingKey()).thenReturn("promotion_event_test_8");
        when(other.getPromotion()).thenReturn(pricing.encode(new Promotion(BigDecimal.ONE, start, start.plusHours(1))));
        when(prices.schedules(1L)).thenReturn(List.of(other));
        conflict(() -> service.setPromotion(9L, offer, OWNER));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
    }

    @Test
    void cannotChangeAnotherShopsSchedule() {
        when(prices.lockShop(OWNER)).thenReturn(Optional.of(2L));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.setPromotion(9L, offer, OWNER)).status());
        assertThrows(ApiException.class, () -> service.removePromotion(9L, "v1", OWNER));
        assertThrows(ApiException.class, () -> service.endPromotion(9L, "v1", OWNER));
        verify(prices, times(3)).lockPromotion(2L, 9L);
        verify(prices, times(3)).lockShop(OWNER);
        verifyNoMoreInteractions(prices);
    }
}

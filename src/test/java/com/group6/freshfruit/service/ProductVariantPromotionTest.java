package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.PromotionRequest;
import com.group6.freshfruit.entity.WeightUnit;
import com.group6.freshfruit.repository.CampaignRepository;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.repository.CostCeilingRepository;
import com.group6.freshfruit.entity.Product;
import com.group6.freshfruit.entity.ProductVariant;
import com.group6.freshfruit.repository.ProductVariantRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.VariantPriceRepository;
import com.group6.freshfruit.util.PromotionPricing;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ProductVariantPromotionTest {
    private final ProductVariantRepository variants = mock(ProductVariantRepository.class);
    private final VariantPriceRepository prices = mock(VariantPriceRepository.class);
    private final UserRepository people = mock(UserRepository.class);
    private final CampaignRepository campaigns = mock(CampaignRepository.class);
    private final VariantPriceRepository.CurrentPriceRow row = mock(VariantPriceRepository.CurrentPriceRow.class);
    private final LocalDateTime start = LocalDateTime.of(2026, 12, 16, 12, 0);
    private final PromotionPricing pricing = new PromotionPricing(new JsonMapper(),
            Clock.fixed(start.atZone(TimeUtil.VN).toInstant(), TimeUtil.VN));
    private final ProductVariantService service = new ProductVariantService(variants, prices,
            null, null, mock(CartRepository.class), mock(CostCeilingRepository.class), people, pricing, campaigns);
    private final PromotionRequest offer = new PromotionRequest(BigDecimal.valueOf(10000), start, start.plusHours(1), null);

    ProductVariantPromotionTest() {
        var product = new Product();
        product.setShopId(1L);
        var variant = mock(ProductVariant.class);
        when(variant.getProduct()).thenReturn(product);
        when(variant.getId()).thenReturn(9L);
        when(variant.getUnit()).thenReturn(mock(WeightUnit.class));
        when(variants.findById(9L)).thenReturn(Optional.of(variant));
        when(variants.findByProduct_IdOrderById(1L)).thenReturn(List.of(variant));
        when(prices.currentPrices(List.of(9L))).thenReturn(List.of(row));
        when(row.getPrice()).thenReturn(BigDecimal.valueOf(50000));
        when(people.shopId()).thenReturn(1L);
    }

    @Test
    void replacesAndRemovesOnlyTheScheduleWithoutWritingPriceHistory() {
        service.setPromotion(9L, offer);
        var revised = new PromotionRequest(BigDecimal.valueOf(5000), start, start.plusHours(3), null);
        service.setPromotion(9L, revised);
        service.removePromotion(9L);
        verify(prices).savePromotion(1L, 9L, pricing.encode(offer.schedule(null)));
        verify(prices).savePromotion(1L, 9L, pricing.encode(revised.schedule(null)));
        verify(prices).removePromotion(1L, 9L);
        verify(prices, times(2)).currentPrices(List.of(9L));
        verifyNoMoreInteractions(prices);
    }

    @Test
    void rejectsMissingOrInsufficientPrice() {
        when(prices.currentPrices(List.of(9L))).thenReturn(List.of()).thenReturn(List.of(row));
        when(row.getPrice()).thenReturn(BigDecimal.valueOf(9999));
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer));
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
    }

    @Test
    void expiryRequiresSellableQuantityAndIncludesLastWarningDay() {
        var today = start.toLocalDate();
        var lot = mock(ProductVariantRepository.SellableLot.class);
        when(lot.getVariantId()).thenReturn(9L);
        when(lot.getPackKg()).thenReturn(BigDecimal.ONE);
        when(lot.getRawKg()).thenReturn(new BigDecimal("0.5"));
        when(lot.getExpiry()).thenReturn(today.plusDays(2));
        when(variants.sellableLots(List.of(9L), today)).thenReturn(List.of(lot));
        when(variants.expiryWarningDays(1L)).thenReturn(2);
        assertNull(service.list(1L, true).getFirst().han_gan_nhat());
        when(lot.getPacked()).thenReturn(1L);
        assertNull(service.list(1L, false).getFirst().han_gan_nhat());
        var result = service.list(1L, true).getFirst();
        assertEquals(today.plusDays(2), result.han_gan_nhat());
        assertTrue(result.sap_het_han());
        when(lot.getExpiry()).thenReturn(today.plusDays(3));
        assertFalse(service.list(1L, true).getFirst().sap_het_han());
    }

    private PromotionRequest request(String fields) {
        return new JsonMapper().readValue("""
                {"so_tien_giam":10000,"bat_dau":"2026-12-16T12:00","ket_thuc":"2026-12-16T13:00"%s}
                """.formatted(fields), PromotionRequest.class);
    }

    @Test
    void linkOnlyOwnEventAndDistinguishOmissionFromRemoval() {
        var linked = request(",\"chien_dich_id\":12");
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.setPromotion(9L, linked)).status());
        var ended = new CampaignRepository.Campaign(12L, "Lễ", null, null, start.minusDays(1), start.minusHours(7), "active", 0);
        when(campaigns.motCuaShop(1L, 12L)).thenReturn(Optional.of(ended));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.setPromotion(9L, linked)).status());
        assertThrows(ApiException.class, () -> service.setPromotion(9L, request(",\"chien_dich_id\":1.2")));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
        var active = new CampaignRepository.Campaign(12L, "Lễ", null, null, start.minusDays(1), start.plusDays(1), "active", 0);
        when(campaigns.motCuaShop(1L, 12L)).thenReturn(Optional.of(active));
        service.setPromotion(9L, linked);
        var stored = pricing.encode(offer.schedule(12L));
        when(row.getPromotion()).thenReturn(stored);
        service.setPromotion(9L, request(""));
        verify(prices, times(2)).savePromotion(1L, 9L, stored);
        service.setPromotion(9L, request(",\"chien_dich_id\":null"));
        verify(prices).savePromotion(1L, 9L, pricing.encode(offer.schedule(null)));
    }

    @Test
    void cannotChangeAnotherShopsSchedule() {
        when(people.shopId()).thenReturn(2L);
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer));
        assertThrows(ApiException.class, () -> service.removePromotion(9L));
        verifyNoInteractions(prices);
    }
}

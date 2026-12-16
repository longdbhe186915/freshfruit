package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.Promotion;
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
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ProductVariantPromotionTest {
    private final ProductVariantRepository variants = mock(ProductVariantRepository.class);
    private final VariantPriceRepository prices = mock(VariantPriceRepository.class);
    private final UserRepository people = mock(UserRepository.class);
    private final LocalDateTime start = LocalDateTime.of(2026, 12, 16, 12, 0);
    private final PromotionPricing pricing = new PromotionPricing(new JsonMapper(),
            Clock.fixed(start.atZone(TimeUtil.VN).toInstant(), TimeUtil.VN));
    private final ProductVariantService service = new ProductVariantService(variants, prices,
            null, null, null, null, people, pricing);
    private final Promotion offer = new Promotion(BigDecimal.valueOf(10000), start, start.plusHours(1));

    ProductVariantPromotionTest() {
        var product = new Product();
        product.setShopId(1L);
        var variant = new ProductVariant();
        variant.setProduct(product);
        when(variants.findById(9L)).thenReturn(Optional.of(variant));
        when(people.shopId()).thenReturn(1L);
    }

    @Test
    void replacesAndRemovesOnlyTheScheduleWithoutWritingPriceHistory() {
        when(prices.currentPrice(9L)).thenReturn(Optional.of(BigDecimal.valueOf(50000)));
        service.setPromotion(9L, offer);
        var revised = new Promotion(BigDecimal.valueOf(5000), start, start.plusHours(3));
        service.setPromotion(9L, revised);
        service.removePromotion(9L);
        verify(prices).savePromotion(1L, 9L, pricing.encode(offer));
        verify(prices).savePromotion(1L, 9L, pricing.encode(revised));
        verify(prices).removePromotion(1L, 9L);
        verify(prices, times(2)).currentPrice(9L);
        verifyNoMoreInteractions(prices);
    }

    @Test
    void rejectsMissingOrInsufficientPrice() {
        when(prices.currentPrice(9L)).thenReturn(Optional.empty()).thenReturn(Optional.of(BigDecimal.valueOf(9999)));
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer));
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer));
        verify(prices, never()).savePromotion(anyLong(), anyLong(), anyString());
    }

    @Test
    void cannotChangeAnotherShopsSchedule() {
        when(people.shopId()).thenReturn(2L);
        assertThrows(ApiException.class, () -> service.setPromotion(9L, offer));
        assertThrows(ApiException.class, () -> service.removePromotion(9L));
        verifyNoInteractions(prices);
    }
}

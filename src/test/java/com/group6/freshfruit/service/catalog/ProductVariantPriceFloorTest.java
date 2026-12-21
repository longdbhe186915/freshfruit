package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.entity.catalog.WeightUnit;
import com.group6.freshfruit.repository.inventory.CostCeilingRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Giá bán cả biến thể không được thấp hơn giá vốn tối đa mỗi kg × kg của biến thể. */
class ProductVariantPriceFloorTest {
    private final ProductVariantRepository variants = mock(ProductVariantRepository.class);
    private final VariantPriceRepository prices = mock(VariantPriceRepository.class);
    private final CostCeilingRepository ceilings = mock(CostCeilingRepository.class);
    private final UserRepository people = mock(UserRepository.class);
    private final ProductVariantService service = new ProductVariantService(variants, prices,
            null, null, null, ceilings, people, null);

    ProductVariantPriceFloorTest() {
        var unit = mock(WeightUnit.class);
        when(unit.getFactorToKg()).thenReturn(BigDecimal.ONE);
        var variant = new ProductVariant();
        variant.setQuantity(new BigDecimal("10"));
        variant.setUnit(unit);
        when(variants.findById(9L)).thenReturn(Optional.of(variant));
        when(people.shopId()).thenReturn(1L);
    }

    /** Biến thể trong test chưa có id nên khóa là null (HashMap cho phép). */
    private void ceilingOfVariant(String perKg) {
        var byId = new HashMap<Long, BigDecimal>();
        byId.put(null, new BigDecimal(perKg));
        when(ceilings.byVariant(1L)).thenReturn(byId);
    }

    @Test
    void rejectsPriceBelowCeilingTimesKg() {
        ceilingOfVariant("13000");
        var e = assertThrows(ApiException.class, () -> service.setPrice(9L, new BigDecimal("129999"), "owner"));
        assertEquals("gia", e.field());
        verify(prices, never()).add(any(), any(), anyString());
    }

    @Test
    void allowsPriceAtOrAboveCeilingTimesKg() {
        ceilingOfVariant("13000");
        service.setPrice(9L, new BigDecimal("130000"), "owner");
        verify(prices).add(9L, new BigDecimal("130000"), "owner");
    }

    @Test
    void noCeilingMeansNoLimit() {
        when(ceilings.byVariant(1L)).thenReturn(new HashMap<>());
        service.setPrice(9L, new BigDecimal("1"), "owner");
        verify(prices).add(9L, new BigDecimal("1"), "owner");
    }
}

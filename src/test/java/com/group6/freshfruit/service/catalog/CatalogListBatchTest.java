package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.util.PromotionPricing;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Optional;
import com.group6.freshfruit.entity.catalog.Category;
import com.group6.freshfruit.entity.catalog.Product;
import com.group6.freshfruit.entity.catalog.ProductImage;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.entity.catalog.WeightUnit;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.catalog.ProductImageRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.repository.inventory.CostCeilingRepository;

class CatalogListBatchTest {
    @Test void productListPreservesOrderImagesSeasonsAndSellingCountsWithoutPerProductQueries() {
        var products=mock(ProductRepository.class);var images=mock(ProductImageRepository.class);
        var variants=mock(ProductVariantRepository.class);
        var newer=product(42L,"Fruit42");var older=product(7L,"Fruit7");
        var primary=mock(ProductImage.class);when(primary.getProductId()).thenReturn(42L);
        when(primary.getUrl()).thenReturn("/uploads/fruit.png");when(primary.isPrimaryImage()).thenReturn(true);
        var count=mock(ProductVariantRepository.SellingCountRow.class);when(count.getProductId()).thenReturn(42L);when(count.getSellingCount()).thenReturn(3L);
        when(products.findAllByOrderByIdDesc()).thenReturn(List.of(newer,older));
        when(images.findByProductIdInOrderByProductIdAscIdAsc(List.of(42L,7L))).thenReturn(List.of(primary));
        when(variants.sellingCounts(List.of(42L,7L))).thenReturn(List.of(count));
        var service=new ProductService(products,images,null,null,variants,null,null);
        var rows=service.list();
        assertEquals(List.of(42L,7L),rows.stream().map(r->r.id()).toList());
        assertEquals("/uploads/fruit.png",rows.getFirst().anh_dai_dien());
        assertEquals(1,rows.getFirst().anh().size());assertEquals(Set.of("winter"),rows.getFirst().mua());
        assertEquals(3,rows.getFirst().so_bien_the_dang_ban());assertEquals(0,rows.getLast().so_bien_the_dang_ban());
        assertTrue(rows.getLast().anh().isEmpty());
        verify(images).findByProductIdInOrderByProductIdAscIdAsc(List.of(42L,7L));
        verify(variants).sellingCounts(List.of(42L,7L));
        verifyNoMoreInteractions(images,variants);
    }
    @Test void variantListPreservesPricesStockUsageAndMissingPriceWithoutPerVariantQueries() {
        var variants=mock(ProductVariantRepository.class);var prices=mock(VariantPriceRepository.class);
        var cart=mock(CartRepository.class);var ceilings=mock(CostCeilingRepository.class);var users=mock(UserRepository.class);
        var pricing=mock(PromotionPricing.class);
        var first=variant(2L);var second=variant(8L);
        when(variants.forShop(1L,null)).thenReturn(List.of(first,second));
        when(users.shopIdOf("owner@test")).thenReturn(Optional.of(1L));
        when(pricing.now()).thenReturn(Instant.parse("2026-12-17T05:00:00Z"));
        when(cart.availableByVariantIds(List.of(2L,8L))).thenReturn(Map.of(2L,17L,8L,0L));
        var usage=mock(ProductVariantRepository.UsageRow.class);when(usage.getVariantId()).thenReturn(2L);when(usage.getUsageCount()).thenReturn(4L);
        when(variants.usageCounts(List.of(2L,8L))).thenReturn(List.of(usage));
        var price=mock(VariantPriceRepository.CurrentPriceRow.class);when(price.getVariantId()).thenReturn(2L);when(price.getPrice()).thenReturn(new BigDecimal("150000.00"));
        when(prices.currentPrices(List.of(2L,8L))).thenReturn(List.of(price));
        when(ceilings.byVariant(1L)).thenReturn(Map.of(2L,new BigDecimal("110000")));
        var service=new ProductVariantService(variants,prices,null,null,cart,ceilings,users,pricing);
        var rows=service.list(null,true,"owner@test");
        assertEquals(List.of(2L,8L),rows.stream().map(r->r.id()).toList());
        assertEquals(new BigDecimal("150000.00"),rows.getFirst().gia());assertNull(rows.getLast().gia());
        assertEquals(BigDecimal.valueOf(17),rows.getFirst().ton());assertEquals(BigDecimal.ZERO,rows.getLast().ton());
        assertTrue(rows.getFirst().co_phat_sinh());assertFalse(rows.getLast().co_phat_sinh());
        assertEquals(new BigDecimal("110000"),rows.getFirst().gia_von_toi_da());
        verify(cart).availableByVariantIds(List.of(2L,8L));verifyNoMoreInteractions(cart);
        verify(variants,never()).usageCount(anyLong());
    }
    @Test void emptyListsDoNotRunBatchQueries() {
        var products=mock(ProductRepository.class);var images=mock(ProductImageRepository.class);var variants=mock(ProductVariantRepository.class);
        assertTrue(new ProductService(products,images,null,null,variants,null,null).list().isEmpty());
        verifyNoInteractions(images,variants);
        var cart=mock(CartRepository.class);var prices=mock(VariantPriceRepository.class);
        var users=mock(UserRepository.class);when(users.shopIdOf("owner@test")).thenReturn(Optional.of(1L));
        assertTrue(new ProductVariantService(variants,prices,null,null,cart,null,users,null).list(null,true,"owner@test").isEmpty());
        verifyNoInteractions(cart,prices);
    }
    private Product product(long id,String name) {
        var p=mock(Product.class);var category=mock(Category.class);
        when(category.getId()).thenReturn(1L);when(category.getName()).thenReturn("Category");
        when(p.getId()).thenReturn(id);when(p.getName()).thenReturn(name);when(p.getCategory()).thenReturn(category);
        when(p.getSeasons()).thenReturn(Set.of("winter"));return p;
    }
    private ProductVariant variant(long id) {
        var v=mock(ProductVariant.class);var unit=mock(WeightUnit.class);when(unit.getCode()).thenReturn("kg");
        when(v.getId()).thenReturn(id);when(v.getQuantity()).thenReturn(new BigDecimal("0.5"));
        var product=product(42L,"Fruit42");
        when(v.getUnit()).thenReturn(unit);when(v.getProduct()).thenReturn(product);return v;
    }
}

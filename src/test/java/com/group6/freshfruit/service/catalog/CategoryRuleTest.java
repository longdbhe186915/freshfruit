package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.entity.catalog.ProductImage;
import com.group6.freshfruit.entity.catalog.ProductVariant;
import com.group6.freshfruit.entity.catalog.Category;
import com.group6.freshfruit.entity.catalog.WeightUnit;
import com.group6.freshfruit.entity.catalog.Product;
import com.group6.freshfruit.repository.catalog.ProductImageRepository;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.util.PromotionPricing;
import java.math.BigDecimal;
import java.time.Clock;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import com.group6.freshfruit.dto.shop.ShopProductDto;
import com.group6.freshfruit.repository.catalog.CategoryRepository;

class CategoryRuleTest {
    private final PromotionPricing pricing = new PromotionPricing(new JsonMapper(), Clock.systemUTC());

    @Test
    void cannotSellProductWithoutSellingVariant() {
        var products = mock(ProductRepository.class);
        var product = new Product();
        product.setStatusCode("draft");
        when(products.findById(1L)).thenReturn(Optional.of(product));
        var service = new ProductService(products, null, null, null, mock(ProductVariantRepository.class), null, pricing);

        assertThrows(ApiException.class, () -> service.setSelling(1L, true));
        assertEquals("draft", product.getStatusCode());
    }

    @Test
    void storefrontReturnsEmptyWhenNoVisibleProductsAreForSale() {
        var products = mock(ProductRepository.class);
        when(products.findStorefrontProducts()).thenReturn(List.of());
        var service = new ProductService(products, null, null, null, null, null, pricing);

        assertEquals(List.of(), service.storefront());
        verify(products).findStorefrontProducts();
    }

    @Test
    void storefrontProductHidesProductInHiddenCategory() {
        var products = mock(ProductRepository.class);
        var hidden = new Product();
        hidden.setStatusCode("on_sale");
        hidden.setCategory(new Category()); // danh mục mặc định là chưa hiện
        when(products.findById(1L)).thenReturn(Optional.of(hidden));
        var service = new ProductService(products, null, null, null, null, null, pricing);

        var missing = assertThrows(ApiException.class, () -> service.storefrontProduct(1L));
        assertEquals("Không có sản phẩm này.", missing.getMessage());
    }

    @Test
    void storefrontUsesBatchedDataAndReturnsCheapestSellingVariantAndPrimaryImage() {
        var products = mock(ProductRepository.class);
        var images = mock(ProductImageRepository.class);
        var variants = mock(ProductVariantRepository.class);
        var prices = mock(VariantPriceRepository.class);

        var productId = 10L;
        var category = mock(Category.class);
        when(category.getId()).thenReturn(3L);
        when(category.getName()).thenReturn("Nhập khẩu");
        var product = mock(Product.class);
        when(product.getId()).thenReturn(productId);
        when(product.getName()).thenReturn("Dâu tây");
        when(product.getDescription()).thenReturn("Tươi");
        when(product.getCategory()).thenReturn(category);
        when(product.getSeasons()).thenReturn(Set.of("winter", "spring"));
        when(products.findStorefrontProducts()).thenReturn(List.of(product));

        var unit = mock(WeightUnit.class);
        when(unit.getCode()).thenReturn("kg");
        var variantProduct = mock(Product.class);
        when(variantProduct.getId()).thenReturn(productId);
        var variant = mock(ProductVariant.class);
        when(variant.getId()).thenReturn(21L);
        when(variant.getProduct()).thenReturn(variantProduct);
        when(variant.isOnSale()).thenReturn(true);
        when(variant.getQuantity()).thenReturn(new BigDecimal("0.500"));
        when(variant.getUnit()).thenReturn(unit);
        when(variants.findSellingByProductIds(List.of(productId))).thenReturn(List.of(variant));
        var sellable = mock(ProductVariantRepository.SellableRow.class);
        when(sellable.getVariantId()).thenReturn(21L);
        when(sellable.getAvailable()).thenReturn(8L);
        when(variants.sellableByVariantIds(List.of(21L))).thenReturn(List.of(sellable));

        var price = mock(VariantPriceRepository.CurrentPriceRow.class);
        when(price.getVariantId()).thenReturn(21L);
        when(price.getPrice()).thenReturn(new BigDecimal("150000.00"));
        when(prices.currentPrices(List.of(21L))).thenReturn(List.of(price));
        var image = new ProductImage();
        image.setProductId(productId);
        image.setUrl("/images/strawberry.jpg");
        image.setPrimaryImage(true);
        when(images.findByProductIdInOrderByProductIdAscIdAsc(List.of(productId))).thenReturn(List.of(image));

        var service = new ProductService(products, images, null, null, variants, prices, pricing);
        var result = service.storefront();

        assertEquals(1, result.size());
        assertEquals("Dâu tây", result.get(0).ten());
        assertEquals("/images/strawberry.jpg", result.get(0).anh());
        assertEquals(new BigDecimal("150000.00"), result.get(0).gia());
        assertEquals("0.5 kg", result.get(0).quy_cach());
        assertEquals(21L, result.get(0).sku_id());
        assertEquals(8L, result.get(0).ton_kha_dung());
        assertEquals(1, result.get(0).bien_the().size());
        assertEquals(8L, result.get(0).bien_the().get(0).ton_kha_dung());
        assertEquals(Set.of("winter", "spring"), Set.copyOf(result.get(0).mua()));
        verify(variants).findSellingByProductIds(List.of(productId));
        verify(variants).sellableByVariantIds(List.of(21L));
        verify(prices).currentPrices(List.of(21L));
        verify(images).findByProductIdInOrderByProductIdAscIdAsc(List.of(productId));
    }

    @Test
    void featuredProductsFilterByCategoryAndSeasonWithoutLoadingWholeCatalogToClient() {
        var service = new ProductService(null, null, null, null, null, null, pricing);
        var p1 = new com.group6.freshfruit.dto.shop.ShopProductDto(
                1L, "Dâu tây", "", 11L, "Nhập khẩu", "/images/dau.jpg",
                new BigDecimal("150000"), "500 g", 101L, List.of("spring", "winter"), 5L, List.of());
        var p2 = new com.group6.freshfruit.dto.shop.ShopProductDto(
                2L, "Xoài cát", "", 10L, "Nội địa", "/images/xoai.jpg",
                new BigDecimal("89000"), "1 kg", 102L, List.of("summer"), 10L, List.of());
        var p3 = new com.group6.freshfruit.dto.shop.ShopProductDto(
                3L, "Cam vàng", "", 11L, "Nhập khẩu", "/images/cam.jpg",
                new BigDecimal("72000"), "1 kg", 103L, List.of("winter"), 0L, List.of());

        var byCat = service.featuredProducts(List.of(p1, p2, p3), "winter", 11L, null, 8);
        assertEquals(List.of(1L, 3L), byCat.stream().map(com.group6.freshfruit.dto.shop.ShopProductDto::id).toList());

        var bySeason = service.featuredProducts(List.of(p1, p2, p3), "winter", null, "summer", 8);
        assertEquals(List.of(2L), bySeason.stream().map(com.group6.freshfruit.dto.shop.ShopProductDto::id).toList());
    }

    @Test
    void deleteProductOnlyWhenNoVariants() {
        var products = mock(ProductRepository.class);
        var variants = mock(ProductVariantRepository.class);
        var product = new Product();
        when(products.findById(1L)).thenReturn(Optional.of(product));
        var service = new ProductService(products, null, null, null, variants, null, pricing);

        when(variants.countByProduct_Id(1L)).thenReturn(1L);
        assertThrows(ApiException.class, () -> service.delete(1L));
        org.mockito.Mockito.verify(products, org.mockito.Mockito.never()).delete(product);

        when(variants.countByProduct_Id(1L)).thenReturn(0L);
        service.delete(1L);
        verify(products).delete(product);
    }

    @Test
    void deleteProductBlockedWhenDbStillReferencesIt() {
        var products = mock(ProductRepository.class);
        var variants = mock(ProductVariantRepository.class);
        when(products.findById(1L)).thenReturn(Optional.of(new Product()));
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("fk")).when(products).flush();
        var service = new ProductService(products, null, null, null, variants, null, pricing);

        assertThrows(ApiException.class, () -> service.delete(1L));
    }

    @Test
    void deleteCategoryOnlyWhenNoProducts() {
        var categories = mock(com.group6.freshfruit.repository.catalog.CategoryRepository.class);
        var products = mock(ProductRepository.class);
        var category = new Category();
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        var service = new CategoryService(categories, products);

        when(products.countByCategory_Id(1L)).thenReturn(2L);
        assertThrows(ApiException.class, () -> service.delete(1L));
        org.mockito.Mockito.verify(categories, org.mockito.Mockito.never()).delete(category);

        when(products.countByCategory_Id(1L)).thenReturn(0L);
        service.delete(1L);
        verify(categories).delete(category);
    }
}

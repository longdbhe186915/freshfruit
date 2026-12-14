package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.entity.AnhSanPham;
import com.group6.freshfruit.entity.BienThe;
import com.group6.freshfruit.entity.DanhMuc;
import com.group6.freshfruit.entity.DonViCan;
import com.group6.freshfruit.entity.SanPham;
import com.group6.freshfruit.repository.AnhSanPhamRepository;
import com.group6.freshfruit.repository.BienTheRepository;
import com.group6.freshfruit.repository.GiaBienTheRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class QuyTacDanhMucTest {

    @Test
    void cannotSellProductWithoutSellingVariant() {
        var products = mock(SanPhamRepository.class);
        var product = new SanPham();
        product.setStatusCode("draft");
        when(products.findById(1L)).thenReturn(Optional.of(product));
        var service = new SanPhamService(products, null, null, null, mock(BienTheRepository.class), null);

        assertThrows(LoiApiException.class, () -> service.setSelling(1L, true));
        assertEquals("draft", product.getStatusCode());
    }

    @Test
    void storefrontReturnsEmptyWhenNoVisibleProductsAreForSale() {
        var products = mock(SanPhamRepository.class);
        when(products.findStorefrontProducts()).thenReturn(List.of());
        var service = new SanPhamService(products, null, null, null, null, null);

        assertEquals(List.of(), service.storefront());
        verify(products).findStorefrontProducts();
    }

    @Test
    void storefrontProductHidesProductInHiddenCategory() {
        var products = mock(SanPhamRepository.class);
        var hidden = new SanPham();
        hidden.setStatusCode("on_sale");
        hidden.setCategory(new DanhMuc()); // danh mục mặc định là chưa hiện
        when(products.findById(1L)).thenReturn(Optional.of(hidden));
        var service = new SanPhamService(products, null, null, null, null, null);

        var missing = assertThrows(LoiApiException.class, () -> service.storefrontProduct(1L));
        assertEquals("Không có sản phẩm này.", missing.getMessage());
    }

    @Test
    void storefrontUsesBatchedDataAndReturnsCheapestSellingVariantAndPrimaryImage() {
        var products = mock(SanPhamRepository.class);
        var images = mock(AnhSanPhamRepository.class);
        var variants = mock(BienTheRepository.class);
        var prices = mock(GiaBienTheRepository.class);

        var productId = 10L;
        var category = mock(DanhMuc.class);
        when(category.getId()).thenReturn(3L);
        when(category.getName()).thenReturn("Nhập khẩu");
        var product = mock(SanPham.class);
        when(product.getId()).thenReturn(productId);
        when(product.getName()).thenReturn("Dâu tây");
        when(product.getDescription()).thenReturn("Tươi");
        when(product.getCategory()).thenReturn(category);
        when(product.getSeasons()).thenReturn(Set.of("winter", "spring"));
        when(products.findStorefrontProducts()).thenReturn(List.of(product));

        var unit = mock(DonViCan.class);
        when(unit.getCode()).thenReturn("kg");
        var variantProduct = mock(SanPham.class);
        when(variantProduct.getId()).thenReturn(productId);
        var variant = mock(BienThe.class);
        when(variant.getId()).thenReturn(21L);
        when(variant.getProduct()).thenReturn(variantProduct);
        when(variant.getQuantity()).thenReturn(new BigDecimal("0.500"));
        when(variant.getUnit()).thenReturn(unit);
        when(variants.findSellingByProductIds(List.of(productId))).thenReturn(List.of(variant));

        var price = mock(GiaBienTheRepository.CurrentPriceRow.class);
        when(price.getVariantId()).thenReturn(21L);
        when(price.getPrice()).thenReturn(new BigDecimal("150000.00"));
        when(prices.currentPrices(List.of(21L))).thenReturn(List.of(price));
        var image = new AnhSanPham();
        image.setProductId(productId);
        image.setUrl("/images/strawberry.jpg");
        image.setPrimaryImage(true);
        when(images.findByProductIdInOrderByProductIdAscIdAsc(List.of(productId))).thenReturn(List.of(image));

        var service = new SanPhamService(products, images, null, null, variants, prices);
        var result = service.storefront();

        assertEquals(1, result.size());
        assertEquals("Dâu tây", result.get(0).ten());
        assertEquals("/images/strawberry.jpg", result.get(0).anh());
        assertEquals(new BigDecimal("150000.00"), result.get(0).gia());
        assertEquals("0.5 kg", result.get(0).quy_cach());
        assertEquals(21L, result.get(0).sku_id());
        assertEquals(Set.of("winter", "spring"), Set.copyOf(result.get(0).mua()));
        verify(variants).findSellingByProductIds(List.of(productId));
        verify(prices).currentPrices(List.of(21L));
        verify(images).findByProductIdInOrderByProductIdAscIdAsc(List.of(productId));
    }
}

package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.entity.Category;
import com.group6.freshfruit.entity.Product;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.ProductVariantRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CategoryRuleTest {

    @Test
    void cannotSellProductWithoutSellingVariant() {
        var products = mock(ProductRepository.class);
        var product = new Product();
        product.setStatusCode("draft");
        when(products.findById(1L)).thenReturn(Optional.of(product));
        var service = new ProductService(products, null, null, null, mock(ProductVariantRepository.class), null);

        assertThrows(ApiException.class, () -> service.setSelling(1L, true));
        assertEquals("draft", product.getStatusCode());
    }

    @Test
    void storefrontHidesProductsNotOnSaleOrInHiddenCategory() {
        var products = mock(ProductRepository.class);
        var draft = new Product();
        draft.setStatusCode("draft");
        var hidden = new Product();
        hidden.setStatusCode("on_sale");
        hidden.setCategory(new Category()); // danh mục mặc định là chưa hiện
        when(products.findAllByOrderByIdDesc()).thenReturn(List.of(draft, hidden));
        var service = new ProductService(products, null, null, null, null, null);

        assertEquals(List.of(), service.storefront());
    }
}

package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.entity.DanhMuc;
import com.group6.freshfruit.entity.SanPham;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.BienTheRepository;
import java.util.List;
import java.util.Optional;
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
    void storefrontHidesProductsNotOnSaleOrInHiddenCategory() {
        var products = mock(SanPhamRepository.class);
        var draft = new SanPham();
        draft.setStatusCode("draft");
        var hidden = new SanPham();
        hidden.setStatusCode("on_sale");
        hidden.setCategory(new DanhMuc()); // danh mục mặc định là chưa hiện
        when(products.findAllByOrderByIdDesc()).thenReturn(List.of(draft, hidden));
        var service = new SanPhamService(products, null, null, null, null, null);

        assertEquals(List.of(), service.storefront());
        when(products.findById(1L)).thenReturn(Optional.of(hidden));
        var missing = assertThrows(LoiApiException.class, () -> service.storefrontProduct(1L));
        assertEquals("Không có sản phẩm này.", missing.getMessage());
    }
}

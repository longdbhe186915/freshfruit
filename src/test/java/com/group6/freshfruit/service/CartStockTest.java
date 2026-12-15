package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.CartItemRequest;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Thêm vào giỏ vượt tồn: hết hẳn thì báo "tạm hết hàng", còn ít thì báo số còn; không ghi giỏ. */
class CartStockTest {

    private static final String EMAIL = "khach@x.vn";
    private static final long SKU = 5L;

    CartRepository cart;
    CartService service;

    @BeforeEach
    void setUp() {
        cart = mock(CartRepository.class);
        var users = mock(UserRepository.class);
        when(users.userId(EMAIL)).thenReturn(Optional.of(7L));
        when(cart.sellingPrice(SKU)).thenReturn(Optional.of(new BigDecimal("150000")));
        when(cart.cartId(7L)).thenReturn(1L);
        when(cart.quantityOf(1L, SKU)).thenReturn(0);
        service = new CartService(cart, mock(ComboRepository.class), users, Clock.systemUTC());
    }

    private String loiKhiThem(long conBan, int soLuong) {
        when(cart.available(SKU)).thenReturn(conBan);
        return assertThrows(ApiException.class, () -> service.add(new CartItemRequest(SKU, soLuong), EMAIL, null)).getMessage();
    }

    @Test
    void hetHangThiBaoTamHetHang() {
        assertEquals("Sản phẩm tạm hết hàng.", loiKhiThem(0, 1));
        verify(cart, never()).upsert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void conItHonSoMuonThemThiBaoSoCon() {
        assertEquals("Chỉ còn 2 sản phẩm trong kho.", loiKhiThem(2, 3));
        verify(cart, never()).upsert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void duTonThiGhiGio() {
        when(cart.available(SKU)).thenReturn(3L);
        service.add(new CartItemRequest(SKU, 3), EMAIL, null);
        verify(cart).upsert(1L, SKU, 3, new BigDecimal("150000"));
    }
}

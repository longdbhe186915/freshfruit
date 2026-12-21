package com.group6.freshfruit.service.cart;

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
import com.group6.freshfruit.dto.cart.AddComboToCartRequest;
import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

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

    // ---------- Tối đa 99 mỗi dòng ----------

    private static final String LOI_99 = "Mỗi sản phẩm trong giỏ tối đa 99, hãy giảm số lượng.";

    @Test
    void themCongDonVuot99ThiBao409KhongGhi() {
        when(cart.available(SKU)).thenReturn(1000L);
        when(cart.quantityOf(1L, SKU)).thenReturn(98);
        var loi = assertThrows(ApiException.class, () -> service.add(new CartItemRequest(SKU, 2), EMAIL, null));
        assertEquals(HttpStatus.CONFLICT, loi.status());
        assertEquals(LOI_99, loi.getMessage());
        verify(cart, never()).upsert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void themComboCongDonVuot99ThiBao409KhongGhi() {
        var combos = mock(ComboRepository.class);
        var users = mock(UserRepository.class);
        when(users.userId(EMAIL)).thenReturn(Optional.of(7L));
        when(combos.dangBanMot(anyLong(), anyLong())).thenReturn(Optional.of(mock(ComboRepository.Combo.class)));
        when(combos.thanhPhan(9L)).thenReturn(List.of(mock(ComboRepository.ThanhPhan.class)));
        when(cart.comboQuantityOf(1L, 9L)).thenReturn(99);
        var gio = new CartService(cart, combos, users, Clock.systemUTC());
        var loi = assertThrows(ApiException.class, () -> gio.addCombo(new AddComboToCartRequest(9L, 1), EMAIL, null));
        assertEquals(HttpStatus.CONFLICT, loi.status());
        verify(cart, never()).upsertCombo(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void doiSoLuongTren99ThiBao409KhongGhi() {
        var loi = assertThrows(ApiException.class, () -> service.setQuantity(3L, new CartItemRequest(null, 100), EMAIL, null));
        assertEquals(HttpStatus.CONFLICT, loi.status());
        verify(cart, never()).setQuantity(anyLong(), anyLong(), anyInt());
    }
}

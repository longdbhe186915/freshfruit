package com.group6.freshfruit.service.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.account.AddressRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.promotion.VoucherService;
import com.group6.freshfruit.service.review.ReviewService;
import com.group6.freshfruit.service.reward.RewardPointService;

/** Mua lại (OrderService.muaLai): chỉ đơn đã kết thúc của chính khách, món hết hàng hay ngừng bán thì bỏ qua. */
class MuaLaiTest {

    static final String EMAIL = "khach@test.vn";
    static final long KHACH = 7L, DON = 30L, GIO = 5L, SHOP = 1L;

    OrderRepository orders;
    CartRepository cart;
    UserRepository people;
    ComboRepository combos;
    OrderService service;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepository.class);
        cart = mock(CartRepository.class);
        people = mock(UserRepository.class);
        combos = mock(ComboRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(KHACH));
        when(people.shopId()).thenReturn(SHOP);
        when(orders.ownerOf(DON)).thenReturn(Optional.of(KHACH));
        when(cart.cartId(KHACH)).thenReturn(GIO);
        service = new OrderService(orders, cart, mock(AddressRepository.class), people,
                mock(VoucherService.class), mock(RewardPointService.class), combos,
                Clock.systemUTC(), mock(NotificationService.class), mock(KhieuNaiService.class),
                mock(ReviewService.class), BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
    }

    private static Map<String, Object> sku(long variantId, int soLuong, String ten) {
        Map<String, Object> r = new HashMap<>();
        r.put("variant_id", variantId);
        r.put("combo_id", null);
        r.put("so_luong", soLuong);
        r.put("ten", ten);
        return r;
    }

    private static Map<String, Object> combo(long comboId, int soLuong, String ten) {
        Map<String, Object> r = new HashMap<>();
        r.put("variant_id", null);
        r.put("combo_id", comboId);
        r.put("so_luong", soLuong);
        r.put("ten", ten);
        return r;
    }

    @Test
    @SuppressWarnings("unchecked")
    void themDuThieuVaBoQua() {
        when(orders.status(DON)).thenReturn(Optional.of("completed"));
        when(orders.dongMuaLai(DON)).thenReturn(List.of(
                sku(11, 2, "Táo"), sku(12, 5, "Cam"), sku(13, 1, "Lê"), combo(40, 1, "Giỏ quà")));
        when(cart.sellingPrice(11)).thenReturn(Optional.of(new BigDecimal("50000")));
        when(cart.available(11)).thenReturn(10L);
        when(cart.quantityOf(GIO, 11)).thenReturn(1);
        when(cart.sellingPrice(12)).thenReturn(Optional.of(new BigDecimal("30000")));
        when(cart.available(12)).thenReturn(3L);
        when(cart.sellingPrice(13)).thenReturn(Optional.empty());
        when(combos.dangBanMot(SHOP, 40)).thenReturn(Optional.empty());

        var out = service.muaLai(DON, EMAIL);

        verify(cart).upsert(GIO, 11, 3, new BigDecimal("50000"));
        verify(cart).upsert(GIO, 12, 3, new BigDecimal("30000"));
        verify(cart, never()).upsert(anyLong(), org.mockito.ArgumentMatchers.eq(13L), anyInt(), any());
        verify(cart, never()).upsertCombo(anyLong(), anyLong(), anyInt(), any());
        assertEquals(2, out.get("so_dong_da_them"));
        var boQua = (List<String>) out.get("bo_qua");
        assertEquals(3, boQua.size());
        assertTrue(boQua.get(0).startsWith("Cam chỉ thêm được 3"), boQua.get(0));
        assertTrue(boQua.get(1).contains("Lê đã ngừng bán"));
        assertTrue(boQua.get(2).contains("Giỏ quà đã ngừng bán"));
    }

    @Test
    void comboDangBanThiCongDon() {
        when(orders.status(DON)).thenReturn(Optional.of("cancelled"));
        when(orders.dongMuaLai(DON)).thenReturn(List.of(combo(40, 2, "Giỏ quà")));
        when(combos.dangBanMot(SHOP, 40)).thenReturn(Optional.of(
                new ComboRepository.Combo(40, "Giỏ quà", "", new BigDecimal("120000"), null, "active", 2, 0)));
        when(combos.thanhPhan(40)).thenReturn(List.of(
                new ComboRepository.ThanhPhan(11, "SKU", "Táo", BigDecimal.ONE, "kg", 1)));
        when(cart.comboQuantityOf(GIO, 40)).thenReturn(1);

        service.muaLai(DON, EMAIL);

        verify(cart).upsertCombo(GIO, 40, 3, new BigDecimal("120000"));
    }

    @Test
    void donDangXuLyHoacCuaNguoiKhacThiTuChoi() {
        when(orders.status(DON)).thenReturn(Optional.of("pending_confirm"));
        assertThrows(ApiException.class, () -> service.muaLai(DON, EMAIL));
        when(orders.ownerOf(31L)).thenReturn(Optional.of(99L));
        assertThrows(ApiException.class, () -> service.muaLai(31L, EMAIL));
        verify(cart, never()).upsert(anyLong(), anyLong(), anyInt(), any());
    }
}

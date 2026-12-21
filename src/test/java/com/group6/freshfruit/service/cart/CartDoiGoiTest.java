package com.group6.freshfruit.service.cart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.repository.cart.CartRepository;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Gợi ý đổi gói ở trang giỏ: giỏ có 1 gói táo 10 kg 210.000 đ, gói 12 kg đang khuyến mãi 200.000 đ. */
class CartDoiGoiTest {

    private static final String EMAIL = "khach@example.com";
    private static final long GOI_10 = 1L;
    private static final long GOI_12 = 2L;

    CartRepository cart;
    CartService service;

    private static Map<String, Object> bienThe(long sku, String kg, String gia) {
        return Map.of("san_pham_id", 9L, "sku_id", sku, "so_luong_quy_cach", new BigDecimal(kg), "don_vi", "kg",
                "he_so_kg", BigDecimal.ONE, "gia", new BigDecimal(gia), "ton_kha_dung", new BigDecimal("50"));
    }

    private void giaGoi12(String gia) {
        when(cart.bienTheCungSanPham(any())).thenReturn(List.of(bienThe(GOI_10, "10", "210000"), bienThe(GOI_12, "12", gia)));
    }

    @BeforeEach
    void setUp() {
        cart = mock(CartRepository.class);
        var users = mock(UserRepository.class);
        when(users.userId(EMAIL)).thenReturn(Optional.of(7L));
        when(cart.userCartId(7L)).thenReturn(Optional.of(1L));
        var dong = new HashMap<String, Object>(Map.of("id", 5L, "sku_id", GOI_10, "so_luong", 1));
        when(cart.items(7L)).thenReturn(List.of(dong));
        when(cart.itemsOfCart(1L)).thenReturn(List.of(dong));
        when(cart.khoiLuongGio(1L)).thenReturn(List.of(Map.of("so_luong_gio", 1, "so_luong_moi_phan", 1,
                "quy_cach", new BigDecimal("10"), "he_so_kg", BigDecimal.ONE)));
        service = new CartService(cart, mock(ComboRepository.class), users, Clock.systemUTC());
    }

    @SuppressWarnings("unchecked")
    @Test
    void trangGioGoiYGoi12Kg() {
        giaGoi12("200000");
        var dong = (List<Map<String, Object>>) service.trangThai(EMAIL, null).get("dong");
        var goiY = (Map<String, Object>) dong.get(0).get("goi_y_doi");
        assertEquals(GOI_12, goiY.get("sku_id"));
        assertEquals(0, new BigDecimal("10000").compareTo((BigDecimal) goiY.get("tiet_kiem")));
    }

    @Test
    void bamDoiThiBoDongCuVaThemGoiMoiTheoGiaKhuyenMai() {
        giaGoi12("200000");
        service.setQuantity(5L, new CartItemRequest(GOI_12, 1), EMAIL, null);
        verify(cart).remove(1L, 5L);
        verify(cart).upsert(1L, GOI_12, 1, new BigDecimal("200000"));
    }

    @Test
    void khuyenMaiVuaHetThiKhongDoi() {
        giaGoi12("250000");
        var loi = assertThrows(ApiException.class, () -> service.setQuantity(5L, new CartItemRequest(GOI_12, 1), EMAIL, null));
        assertFalse(loi.getMessage().isBlank());
        verify(cart, never()).remove(anyLong(), anyLong());
        verify(cart, never()).upsert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void doiGoiCongDonVuot99ThiBao409KhongGhi() {
        var goi12 = new HashMap<String, Object>(bienThe(GOI_12, "12", "200000"));
        goi12.put("ton_kha_dung", new BigDecimal("500")); // đủ hàng: chỉ còn giới hạn 99 chặn
        when(cart.bienTheCungSanPham(any())).thenReturn(List.of(bienThe(GOI_10, "10", "210000"), goi12));
        // Dòng gói 12 kg đã có 60, dòng gói 10 kg có 50: đổi thì dòng 12 kg thành 110 > 99.
        var cu = new HashMap<String, Object>(Map.of("id", 5L, "sku_id", GOI_10, "so_luong", 50));
        var moi = new HashMap<String, Object>(Map.of("id", 6L, "sku_id", GOI_12, "so_luong", 60));
        when(cart.itemsOfCart(1L)).thenReturn(List.of(cu, moi));
        var loi = assertThrows(ApiException.class, () -> service.setQuantity(5L, new CartItemRequest(GOI_12, 50), EMAIL, null));
        assertEquals(HttpStatus.CONFLICT, loi.status());
        assertEquals("Mỗi sản phẩm trong giỏ tối đa 99, hãy giảm số lượng.", loi.getMessage());
        verify(cart, never()).remove(anyLong(), anyLong());
        verify(cart, never()).upsert(anyLong(), anyLong(), anyInt(), any());
    }
}

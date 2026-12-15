package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.AddressRepository;
import com.group6.freshfruit.repository.OrderRepository;
import com.group6.freshfruit.repository.CartRepository;
import com.group6.freshfruit.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Đơn của tôi: khách chỉ thao tác đơn của mình; đơn guest cùng SĐT chỉ lộ vài cột tóm tắt. */
class MyOrdersTest {

    private static final String EMAIL = "khach@x.vn";

    OrderRepository orders;
    UserRepository people;
    ComboRepository combos;
    OrderService service;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepository.class);
        people = mock(UserRepository.class);
        combos = mock(ComboRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangCuaToiTest.java
        service = new DonHangService(orders, mock(GioHangRepository.class), mock(DiaChiRepository.class), people,
                mock(VoucherService.class), mock(DiemThuongService.class), combos,
                Clock.systemUTC(), mock(ThongBaoService.class),
                BigDecimal.TEN, BigDecimal.valueOf(20000), 5);
=======
        service = new OrderService(orders, mock(CartRepository.class), mock(AddressRepository.class), people,
                mock(VoucherService.class), mock(RewardPointService.class), combos,
                mock(StoreHoursService.class), Clock.systemUTC(), mock(NotificationService.class),
                BigDecimal.TEN, BigDecimal.valueOf(20000));
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/MyOrdersTest.java
    }

    private static Map<String, Object> dong(long id, long userId, int donGuest) {
        Map<String, Object> r = new HashMap<>();
        r.put("id", id);
        r.put("user_id", userId);
        r.put("ma", "DH-" + id);
        r.put("trang_thai", "pending_confirm");
        r.put("ngay_dat", "2026-12-15T03:00");
        r.put("ngay_giao", LocalDate.of(2026, 12, 16));
        r.put("tong_tien", new BigDecimal("150000"));
        r.put("khach", "Người đặt khác");
        r.put("sdt_khach", "0911111111");
        r.put("dia_chi", "1 Phố Thử");
        r.put("don_guest", donGuest);
        return r;
    }

    @Test
    void donGuestChiTraCotTomTat() {
        when(people.phoneOf(7L)).thenReturn(Optional.of("0900000005"));
        when(orders.lichSuMuaGomGuest(7L, "0900000005")).thenReturn(List.of(dong(1L, 7L, 0), dong(2L, 9L, 1)));

        var rows = service.lichSuMua(EMAIL, true);

        assertEquals(Set.of("ma", "ngay_dat", "ngay_giao", "tong_tien", "trang_thai", "don_guest"), rows.get(1).keySet());
        assertEquals(true, rows.get(1).get("don_guest"));
        assertEquals("DH-2", rows.get(1).get("ma"));
        // Đơn của chính khách giữ đủ cột để mở chi tiết.
        assertEquals(false, rows.get(0).get("don_guest"));
        assertTrue(rows.get(0).containsKey("id") && rows.get(0).containsKey("dia_chi"));
    }

    @Test
    void hanThanhToanTraIsoUtcODanhSachVaChiTiet() {
        var row = dong(1L, 7L, 0);
        row.put("han_thanh_toan", LocalDateTime.of(2026, 12, 15, 3, 20, 5)); // cột UTC
        when(orders.list(7L, null)).thenReturn(List.of(row));
        when(orders.ownerOf(1L)).thenReturn(Optional.of(7L));
        when(orders.find(1L)).thenReturn(Optional.of(row));

        assertEquals("2026-12-15T03:20:05Z", service.lichSuMua(EMAIL, false).get(0).get("han_thanh_toan"));
        assertEquals("2026-12-15T03:20:05Z", service.detailForCustomer(1L, EMAIL).get("han_thanh_toan"));

        var cod = dong(2L, 7L, 0);
        cod.put("han_thanh_toan", null);
        when(orders.list(7L, null)).thenReturn(List.of(cod));
        assertEquals(null, service.lichSuMua(EMAIL, false).get(0).get("han_thanh_toan"), "đơn COD không có hạn");
    }

    @Test
    @SuppressWarnings("unchecked")
    void chiTietComboLietKeMonBenTrong() {
        when(orders.ownerOf(1L)).thenReturn(Optional.of(7L));
        when(orders.find(1L)).thenReturn(Optional.of(dong(1L, 7L, 0)));
        Map<String, Object> sku = new HashMap<>(Map.of("id", 10L, "sku", "CAM-1KG", "ten", "Cam", "so_luong", 1));
        Map<String, Object> combo = new HashMap<>(Map.of("id", 11L, "combo_id", 3L, "ten", "Combo sáng", "so_luong", 2));
        combo.put("sku", null);
        when(orders.items(1L)).thenReturn(List.of(sku, combo));
        when(combos.thanhPhan(3L)).thenReturn(List.of(
                new ComboRepository.ThanhPhan(21L, "TAO-500G", "Táo", new BigDecimal("500"), "g", 2),
                new ComboRepository.ThanhPhan(22L, "CAM-1KG", "Cam", BigDecimal.ONE, "kg", 1)));

        var dong = (List<Map<String, Object>>) service.detailForCustomer(1L, EMAIL).get("dong");

        assertTrue(!dong.get(0).containsKey("thanh_phan"), "dòng SKU không có thành phần");
        assertEquals(List.of(Map.of("ten", "Táo", "sku", "TAO-500G", "so_luong", 4), Map.of("ten", "Cam", "sku", "CAM-1KG", "so_luong", 2)),
                dong.get(1).get("thanh_phan"), "số món = số trong combo × 2 combo");
    }

    @Test
    void donNguoiKhacTra404() {
        when(orders.ownerOf(5L)).thenReturn(Optional.of(9L));

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.detailForCustomer(5L, EMAIL)).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.cancel(5L, "đổi ý", EMAIL)).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.confirmReceived(5L, EMAIL)).status());
        verify(orders, never()).find(anyLong());
        verify(orders, never()).changeStatus(anyLong(), anyString(), anyString(), any(), anyLong());
    }
}

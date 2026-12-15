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

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.DiaChiRepository;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.GioHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Đơn của tôi: khách chỉ thao tác đơn của mình; đơn guest cùng SĐT chỉ lộ vài cột tóm tắt. */
class DonHangCuaToiTest {

    private static final String EMAIL = "khach@x.vn";

    DonHangRepository orders;
    NguoiDungRepository people;
    DonHangService service;

    @BeforeEach
    void setUp() {
        orders = mock(DonHangRepository.class);
        people = mock(NguoiDungRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
        service = new DonHangService(orders, mock(GioHangRepository.class), mock(DiaChiRepository.class), people,
                mock(VoucherService.class), mock(DiemThuongService.class), mock(ComboRepository.class),
                mock(GioMoCuaService.class), Clock.systemUTC(), mock(ThongBaoService.class),
                BigDecimal.TEN, BigDecimal.valueOf(20000));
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
    void donNguoiKhacTra404() {
        when(orders.ownerOf(5L)).thenReturn(Optional.of(9L));

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(LoiApiException.class, () -> service.detailForCustomer(5L, EMAIL)).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(LoiApiException.class, () -> service.cancel(5L, "đổi ý", EMAIL)).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(LoiApiException.class, () -> service.confirmReceived(5L, EMAIL)).status());
        verify(orders, never()).find(anyLong());
        verify(orders, never()).changeStatus(anyLong(), anyString(), anyString(), any(), anyLong());
    }
}

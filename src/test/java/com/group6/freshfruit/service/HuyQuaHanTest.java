package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.repository.ComboRepository;
import com.group6.freshfruit.repository.DiaChiRepository;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.DonHangRepository.Giu;
import com.group6.freshfruit.repository.GioHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.util.ThoiGian;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Chuỗi hủy đơn quá hạn: chỉ khi UPDATE có điều kiện hủy được thì mới nhả hàng và hoàn điểm. */
class HuyQuaHanTest {

    /** 10:00 giờ Việt Nam = 03:00 UTC; cột datetime lưu UTC. */
    private static final LocalDateTime BAY_GIO_UTC = LocalDateTime.of(2026, 12, 13, 3, 0);
    private static final Clock CLOCK = Clock.fixed(BAY_GIO_UTC.toInstant(ZoneOffset.UTC), ThoiGian.VN);

    DonHangRepository orders;
    NguoiDungRepository people;
    DiemThuongService points;
    DonHangService service;

    @BeforeEach
    void setUp() {
        orders = mock(DonHangRepository.class);
        people = mock(NguoiDungRepository.class);
        points = mock(DiemThuongService.class);
        service = new DonHangService(orders, mock(GioHangRepository.class), mock(DiaChiRepository.class), people,
                mock(VoucherService.class), points, mock(ComboRepository.class), mock(GioMoCuaService.class), CLOCK,
                mock(ThongBaoService.class));
    }

    @Test
    void huyDuocThiNhaHangVaHoanDiem() {
        when(orders.cancelOverdue(9L, BAY_GIO_UTC)).thenReturn(1);
        when(orders.ownerOf(9L)).thenReturn(Optional.of(7L));
        when(orders.holds(9L)).thenReturn(List.of(new Giu(11L, 21L, 2), new Giu(12L, 22L, 1)));
        when(people.shopId()).thenReturn(1L);
        when(orders.insertDoc(eq(1L), anyString(), eq("release"), eq(9L), eq(7L))).thenReturn(50L);

        assertTrue(service.huyQuaHan(9L));

        verify(orders).insertDocLine(50L, 11L, 21L, -2, 9L);
        verify(orders).insertDocLine(50L, 12L, 22L, -1, 9L);
        verify(points).hoanDiemKhiHuy(9L);
    }

    @Test
    void jobSoHanBangDongHoJavaDoiSangUtc() {
        // SQL lọc `payment_due_at < ?`: hạn 02:59:59 (quá 1 giây) bị chọn và hủy, hạn đúng 03:00:00 thì chưa.
        service.donQuaHan(100);
        verify(orders).overdueOnline(BAY_GIO_UTC, 100);
        service.huyQuaHan(9L);
        verify(orders).cancelOverdue(9L, BAY_GIO_UTC);
    }

    @Test
    void donVuaThanhToanThiKhongLamGi() {
        when(orders.cancelOverdue(9L, BAY_GIO_UTC)).thenReturn(0);

        assertFalse(service.huyQuaHan(9L));

        verify(orders, never()).insertDoc(anyLong(), anyString(), anyString(), anyLong(), anyLong());
        verify(orders, never()).insertDocLine(anyLong(), anyLong(), anyLong(), anyInt(), anyLong());
        verify(points, never()).hoanDiemKhiHuy(anyLong());
    }
}

package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.CauHinhBanHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.util.ThoiGian;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Giờ mở cửa 07:00–21:00 giờ Việt Nam: mở trong [mở, đóng), giờ mở lại, và kiểm dữ liệu nhập. */
class GioMoCuaTest {

    private static final GioMoCua GIO = new GioMoCua(LocalTime.of(7, 0), LocalTime.of(21, 0));

    /** Đồng hồ cố định ở giờ Việt Nam cho ngày 13/12/2026. */
    private static Clock luc(int gio, int phut) {
        var vn = LocalDateTime.of(2026, 12, 13, gio, phut).atZone(ThoiGian.VN);
        return Clock.fixed(vn.toInstant(), java.time.ZoneOffset.UTC); // máy chủ chạy UTC vẫn phải tính theo VN
    }

    @Test
    void cacMocGio() {
        assertFalse(GIO.dangMo(luc(6, 59)), "trước giờ mở");
        assertTrue(GIO.dangMo(luc(7, 0)), "đúng giờ mở");
        assertTrue(GIO.dangMo(luc(20, 59)), "trước giờ đóng");
        assertFalse(GIO.dangMo(luc(21, 0)), "đúng giờ đóng");
        assertFalse(GIO.dangMo(luc(23, 30)), "sau giờ đóng");
    }

    @Test
    void gioMoLai() {
        assertEquals(LocalDateTime.of(2026, 12, 13, 7, 0), GIO.moLaiLuc(luc(5, 0)), "trước giờ mở: mở lại hôm nay");
        assertEquals(LocalDateTime.of(2026, 12, 14, 7, 0), GIO.moLaiLuc(luc(21, 0)), "sau giờ đóng: mở lại ngày mai");
    }

    @Test
    void tuChuoiHopLe() {
        assertEquals(GIO, GioMoCua.tuChuoi("07:00", "21:00"));
    }

    @Test
    void tuChuoiSaiBaoDungO() {
        assertEquals("gio_mo", assertThrows(LoiApiException.class, () -> GioMoCua.tuChuoi("7:00", "21:00")).field());
        assertEquals("gio_mo", assertThrows(LoiApiException.class, () -> GioMoCua.tuChuoi(null, "21:00")).field());
        assertEquals("gio_mo", assertThrows(LoiApiException.class, () -> GioMoCua.tuChuoi("24:00", "23:00")).field());
        assertEquals("gio_dong", assertThrows(LoiApiException.class, () -> GioMoCua.tuChuoi("07:00", "21:00:00")).field());
        var bangNhau = assertThrows(LoiApiException.class, () -> GioMoCua.tuChuoi("09:00", "09:00"));
        assertEquals(HttpStatus.BAD_REQUEST, bangNhau.status());
        assertEquals("gio_dong", bangNhau.field());
        assertEquals("gio_dong", assertThrows(LoiApiException.class, () -> GioMoCua.tuChuoi("22:00", "06:00")).field());
    }

    @Test
    void ngoaiGioNem409StoreClosed() {
        var repo = mock(CauHinhBanHangRepository.class);
        var people = mock(NguoiDungRepository.class);
        when(people.shopId()).thenReturn(1L);
        when(repo.gioMoCua(1L)).thenReturn(GIO);

        new GioMoCuaService(repo, people, luc(10, 0)).kiemTraDangMo();

        var e = assertThrows(LoiApiException.class, () -> new GioMoCuaService(repo, people, luc(22, 0)).kiemTraDangMo());
        assertEquals(HttpStatus.CONFLICT, e.status());
        assertEquals("STORE_CLOSED", e.code());
        assertTrue(e.getMessage().contains("07:00 ngày 14/12/2026"), e.getMessage());
    }

    @Test
    void luuSaiKhongGhiDb() {
        var repo = mock(CauHinhBanHangRepository.class);
        var people = mock(NguoiDungRepository.class);
        var service = new GioMoCuaService(repo, people, luc(10, 0));
        assertThrows(LoiApiException.class, () -> service.luu("21:00", "07:00"));
        org.mockito.Mockito.verifyNoInteractions(repo);

        when(people.shopId()).thenReturn(1L);
        service.luu("06:30", "22:00");
        verify(repo).luuGioMoCua(1L, new GioMoCua(LocalTime.of(6, 30), LocalTime.of(22, 0)));
    }
}

package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.SanPhamRepository;
import com.group6.freshfruit.repository.TrangTraiRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ThuHoachServiceTest {
    private final TrangTraiRepository farm = mock(TrangTraiRepository.class);
    private final NguoiDungRepository users = mock(NguoiDungRepository.class);
    private final ThuHoachService service = new ThuHoachService(farm, mock(SanPhamRepository.class), users, null);

    @Test
    void chiCongKgDatMotLan() {
        when(farm.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("handed_kg", BigDecimal.TEN, "lot_id", 3L)));
        when(users.userId("field")).thenReturn(Optional.of(7L));
        when(farm.update(startsWith("UPDATE handovers"), any(Object[].class))).thenReturn(1, 0);
        service.receive(2, BigDecimal.ONE, "field", "Dập");
        assertThrows(LoiApiException.class, () -> service.receive(2, BigDecimal.ONE, "field", "Dập"));
        verify(farm).update(startsWith("UPDATE lots"), eq(BigDecimal.ONE), eq(3L));
    }

    @Test
    void loaiMotPhanPhaiCoLyDo() {
        when(farm.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("handed_kg", BigDecimal.TEN)));
        assertThrows(LoiApiException.class, () -> service.receive(2, new BigDecimal("9.999"), "field", "  "));
        verify(farm, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void khongVuotKgGiao() {
        when(farm.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("handed_kg", BigDecimal.ONE)));
        assertThrows(LoiApiException.class, () -> service.receive(2, BigDecimal.TEN, "field", null));
        verify(farm, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void khachChiThayHoatDongDaChon() {
        String note = GhiNhanService.diaryNote(List.of("Tưới nước", "Tỉa quả"), "Nội bộ");
        var log = TruyXuatService.publicLog(Map.of("first_line", note.lines().findFirst().orElseThrow(),
                "log_day", "2026-12-10", "stage", "Nuôi quả", "photos", "Nội bộ"));
        assertEquals("Tưới nước, Tỉa quả", log.get("activities"));
        assertFalse(log.toString().contains("Nội bộ"));
        assertEquals("", TruyXuatService.publicLog(Map.of("first_line", "Ghi chú cũ", "log_day", "2026-12-10")).get("activities"));
        assertThrows(LoiApiException.class, () -> GhiNhanService.diaryNote(List.of("Nội bộ"), null));
    }
}

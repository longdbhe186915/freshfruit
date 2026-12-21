package com.group6.freshfruit.service.farm;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.farm.FarmRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HarvestServiceTest {
    private final FarmRepository farm = mock(FarmRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final HarvestService service = new HarvestService(farm, mock(ProductRepository.class), users, null);

    @Test
    void chiCongKgDatMotLan() {
        when(farm.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("handed_kg", BigDecimal.TEN, "lot_id", 3L)));
        when(users.userId("field")).thenReturn(Optional.of(7L));
        when(farm.update(startsWith("UPDATE handovers"), any(Object[].class))).thenReturn(1, 0);
        service.receive(2, BigDecimal.ONE, "field", "Dập");
        assertThrows(ApiException.class, () -> service.receive(2, BigDecimal.ONE, "field", "Dập"));
        verify(farm).update(startsWith("UPDATE lots"), eq(BigDecimal.ONE), eq(3L));
    }

    @Test
    void loaiMotPhanPhaiCoLyDo() {
        when(farm.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("handed_kg", BigDecimal.TEN)));
        assertThrows(ApiException.class, () -> service.receive(2, new BigDecimal("9.999"), "field", "  "));
        verify(farm, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void khongVuotKgGiao() {
        when(farm.rows(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("handed_kg", BigDecimal.ONE)));
        assertThrows(ApiException.class, () -> service.receive(2, BigDecimal.TEN, "field", null));
        verify(farm, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void khachChiThayHoatDongDaChon() {
        String note = FarmLogService.diaryNote(List.of("Tưới nước", "Tỉa quả"), "Nội bộ");
        var log = TraceabilityService.publicLog(Map.of("first_line", note.lines().findFirst().orElseThrow(),
                "log_day", "2026-12-10", "stage", "Nuôi quả", "photos", "Nội bộ"));
        assertEquals("Tưới nước, Tỉa quả", log.get("activities"));
        assertFalse(log.toString().contains("Nội bộ"));
        assertEquals("", TraceabilityService.publicLog(Map.of("first_line", "Ghi chú cũ", "log_day", "2026-12-10")).get("activities"));
        assertThrows(ApiException.class, () -> FarmLogService.diaryNote(List.of("Nội bộ"), null));
    }
}

package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.HenGiaoLaiRequest;
import com.group6.freshfruit.repository.*;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

class GiaoHangHenLaiServiceTest {
    final GiaoHangRepository shipping = mock(GiaoHangRepository.class);
    final ThongBaoService notices = mock(ThongBaoService.class);
    final GiaoHangService service = new GiaoHangService(shipping, mock(DonHangRepository.class), mock(NguoiDungRepository.class), new ObjectMapper(), notices);

    @Test void rejectsPastMissingReasonAndUnknownShipmentWithoutWriting() {
        for (var form : java.util.List.of(new HenGiaoLaiRequest(Instant.EPOCH, "Hẹn lại", 1L),
                new HenGiaoLaiRequest(Instant.now().plusSeconds(3600), "   ", 1L),
                new HenGiaoLaiRequest(Instant.now().plusSeconds(3600), "Lý do", 0L))) {
            assertEquals(HttpStatus.BAD_REQUEST, assertThrows(LoiApiException.class, () -> service.reschedule(1, form, "staff@test")).status());
        }
        when(shipping.shipment(99)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(LoiApiException.class, () -> service.reschedule(99,
                new HenGiaoLaiRequest(Instant.now().plusSeconds(3600), "Lý do", 1L), "staff@test")).status());
        verify(shipping, never()).reschedule(anyLong(), anyLong(), any());
        verifyNoInteractions(notices);
    }

    @Test void oneConditionalUpdateWinsAndNotificationPreservesEscapedReason() {
        var at = Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        var form = new HenGiaoLaiRequest(at, "Khách hẹn \"chiều\"\nCổng <B>", 2L);
        when(shipping.shipment(1)).thenReturn(Optional.of(Map.of("don_id", 10L, "nhan_vien_id", 5L, "ma_van_don", "VD1")));
        when(shipping.reschedule(1, 2, at)).thenReturn(1).thenReturn(0);
        service.reschedule(1, form, "staff@test");
        var payload = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(notices).gui(eq(5L), eq("order_status"), anyString(), anyString(), payload.capture());
        var event = new ObjectMapper().readTree(payload.getValue());
        assertEquals(form.ly_do(), event.get("ly_do").asText());
        assertEquals(at.toString(), event.get("hen_lai_luc").asText());
        assertEquals("staff@test", event.get("nguoi_hen").asText());
        assertEquals(HttpStatus.CONFLICT, assertThrows(LoiApiException.class, () -> service.reschedule(1, form, "staff@test")).status());
        verifyNoMoreInteractions(notices);
        verify(shipping, never()).startAttempt(anyLong(), anyLong());
    }
}

package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.delivery.RescheduleDeliveryRequest;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.service.notification.NotificationService;

class DeliveryRescheduleServiceTest {
    final DeliveryRepository shipping = mock(DeliveryRepository.class);
    final NotificationService notices = mock(NotificationService.class);
    final DeliveryService service = new DeliveryService(shipping, mock(OrderRepository.class), mock(UserRepository.class), new ObjectMapper(), notices);

    @Test void rejectsPastMissingReasonAndUnknownShipmentWithoutWriting() {
        for (var form : java.util.List.of(new RescheduleDeliveryRequest(Instant.EPOCH, "Hẹn lại", 1L),
                new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "   ", 1L),
                new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Lý do", 0L))) {
            assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.reschedule(1, form, "staff@test")).status());
        }
        when(shipping.shipment(99)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.reschedule(99,
                new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Lý do", 1L), "staff@test")).status());
        verify(shipping, never()).reschedule(anyLong(), anyLong(), any());
        verifyNoInteractions(notices);
    }

    @Test void oneConditionalUpdateWinsAndNotificationPreservesEscapedReason() {
        var at = Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        var form = new RescheduleDeliveryRequest(at, "Khách hẹn \"chiều\"\nCổng <B>", 2L);
        when(shipping.shipment(1)).thenReturn(Optional.of(Map.of("don_id", 10L, "nhan_vien_id", 5L, "ma_van_don", "VD1")));
        when(shipping.reschedule(1, 2, at)).thenReturn(1).thenReturn(0);
        service.reschedule(1, form, "staff@test");
        var payload = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(notices).gui(eq(5L), eq("order_status"), anyString(), anyString(), payload.capture());
        var event = new ObjectMapper().readTree(payload.getValue());
        assertEquals(form.ly_do(), event.get("ly_do").asText());
        assertEquals(at.toString(), event.get("hen_lai_luc").asText());
        assertEquals("staff@test", event.get("nguoi_hen").asText());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.reschedule(1, form, "staff@test")).status());
        verifyNoMoreInteractions(notices);
        verify(shipping, never()).startAttempt(anyLong(), anyLong());
    }
    @Test void refusedDeliveryCannotBeRescheduledOrSendNotification() {
        when(shipping.shipment(1)).thenReturn(Optional.of(Map.of("ly_do_that_bai", "refused")));
        var form = new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Retry", 1L);
        var error = assertThrows(ApiException.class, () -> service.reschedule(1, form, "staff@test"));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(shipping, never()).reschedule(anyLong(), anyLong(), any());
        verifyNoInteractions(notices);
    }
}

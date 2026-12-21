package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.service.notification.NotificationService;

class DeliveryDetailTest {
    final DeliveryRepository shipping = mock(DeliveryRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final DeliveryService service = new DeliveryService(shipping, null, users, new ObjectMapper(), mock(NotificationService.class));

    void history() {
        when(shipping.milestones(1L)).thenReturn(Map.of("trang_thai_don", "delivered"));
        when(shipping.shipmentItems(1L)).thenReturn(List.of(Map.of("ten", "Dâu tây")));
        when(shipping.attempts(1L)).thenReturn(List.of(Map.of("lan_giao", 2, "anh", "[\"/uploads/proof.webp\"]")));
    }

    @Test void assignedStaffCanReadDeliveredShipmentAndPhotos() {
        when(users.userId("driver@test")).thenReturn(Optional.of(10L));
        when(shipping.shipmentForStaff(1L, 10L)).thenReturn(Optional.of(Map.of("id", 1L, "trang_thai", "delivered")));
        history();
        var result = service.detailForStaff(1L, "driver@test");
        var attempts = (List<?>) result.get("lich_su");
        assertEquals(List.of("/uploads/proof.webp"), ((Map<?, ?>) attempts.getFirst()).get("anh"));
        assertEquals("delivered", ((Map<?, ?>) result.get("van_don")).get("trang_thai_don"));
        verify(shipping, never()).shipment(anyLong());
    }

    @Test void anotherOrMissingShipmentDoesNotReadHistoryOrItems() {
        when(users.userId("other@test")).thenReturn(Optional.of(20L));
        when(shipping.shipmentForStaff(1L, 20L)).thenReturn(Optional.empty());
        assertThrows(ApiException.class, () -> service.detailForStaff(1L, "other@test"));
        verify(shipping, never()).attempts(anyLong());
        verify(shipping, never()).shipmentItems(anyLong());
        verify(shipping, never()).milestones(anyLong());
    }

    @Test void managerCanReadUnassignedShipmentWithEmptyHistory() {
        when(shipping.shipment(1L)).thenReturn(Optional.of(Map.of("id", 1L, "trang_thai", "created")));
        when(shipping.milestones(1L)).thenReturn(Map.of());
        when(shipping.shipmentItems(1L)).thenReturn(List.of());
        when(shipping.attempts(1L)).thenReturn(List.of());
        assertEquals(List.of(), service.detailForShop(1L).get("lich_su"));
        verifyNoInteractions(users);
    }

    @Test void missingShipmentDoesNotReadHistoryForManager() {
        when(shipping.shipment(99L)).thenReturn(Optional.empty());
        assertThrows(ApiException.class, () -> service.detailForShop(99L));
        verify(shipping, never()).attempts(anyLong());
    }
}

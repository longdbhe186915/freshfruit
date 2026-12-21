package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.service.notification.NotificationService;

class DeliveryHistoryServiceTest {
    @Test void historyIncludesFinishedShipmentsAndAlwaysQueriesAuthenticatedDriver() {
        var shipping = mock(DeliveryRepository.class);
        var users = mock(UserRepository.class);
        var service = new DeliveryService(shipping, mock(OrderRepository.class), users,
                new ObjectMapper(), mock(NotificationService.class));
        when(users.userId("driver@test")).thenReturn(Optional.of(5L));
        when(shipping.shipments(null, 5L)).thenReturn(List.of(
                Map.of("trang_thai", "in_transit"), Map.of("trang_thai", "delivered"), Map.of("trang_thai", "returned")));
        assertEquals(1, service.mine("driver@test").size());
        assertEquals(3, service.mine("driver@test", true).size());
        verify(shipping, times(2)).shipments(null, 5L);
        verify(shipping, never()).shipments(null, null);
    }
}

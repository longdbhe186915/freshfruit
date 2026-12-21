package com.group6.freshfruit.service.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.notification.NotificationRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock NotificationRepository notifications;
    @Mock UserRepository users;
    @InjectMocks NotificationService service;

    @Test
    void markReadThrowsNotFoundForForeignNotification() {
        when(users.userId("khach@a.vn")).thenReturn(Optional.of(10L));
        when(notifications.exists(10L, 99L)).thenReturn(false);

        var err = assertThrows(ApiException.class, () -> service.markRead(99L, "khach@a.vn"));
        assertEquals(HttpStatus.NOT_FOUND, err.status());
        verify(notifications, never()).markRead(10L, 99L);
    }

    @Test
    void guiChoVaiTroSendsToAllUsersInRole() {
        when(notifications.userIdsByRole("shop_owner")).thenReturn(List.of(2L, 3L));

        service.guiChoVaiTro("shop_owner", "order_status", "Đơn mới", "Có đơn hàng mới", "{\"order_id\":7}");

        verify(notifications).insert(2L, "order_status", "Đơn mới", "Có đơn hàng mới", "{\"order_id\":7}");
        verify(notifications).insert(3L, "order_status", "Đơn mới", "Có đơn hàng mới", "{\"order_id\":7}");
    }
}

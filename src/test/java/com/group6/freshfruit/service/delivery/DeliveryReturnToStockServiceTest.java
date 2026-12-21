package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.delivery.RescheduleDeliveryRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.service.notification.NotificationService;

class DeliveryReturnToStockServiceTest {

    final DeliveryRepository shipping = mock(DeliveryRepository.class);
    final OrderRepository orders = mock(OrderRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final NotificationService notices = mock(NotificationService.class);
    final DeliveryService service = new DeliveryService(shipping, orders, users, new ObjectMapper(), notices);

    private static Map<String, Object> shipment(String status) {
        var map = new LinkedHashMap<String, Object>();
        map.put("id", 1L);
        map.put("don_id", 10L);
        map.put("ma_van_don", "VD-261215-001");
        map.put("ma_don", "DH-261215-001");
        map.put("trang_thai", status);
        map.put("nhan_vien_id", 5L);
        map.put("phan_cong_luc", "2026-12-15T00:00:00Z");
        map.put("ban_giao_luc", "2026-12-15T01:00:00Z");
        return map;
    }

    @Test
    void rejectsInvalidReasonSnapshotMissingShipmentAndInvalidStates() {
        for (var bad : List.of(new ReturnToStockRequest("   ", 1L),
                new ReturnToStockRequest("a".repeat(501), 1L),
                new ReturnToStockRequest("Hàng hỏng", 0L))) {
            assertEquals(HttpStatus.BAD_REQUEST,
                    assertThrows(ApiException.class, () -> service.requestReturn(1L, bad, "staff@test")).status());
        }

        when(shipping.shipment(99L)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> service.requestReturn(99L, new ReturnToStockRequest("Hoàn", 1L), "staff@test")).status());

        for (String status : List.of("created", "assigned", "handed_over", "in_transit", "rescheduled", "delivered", "returning", "returned")) {
            when(shipping.shipment(1L)).thenReturn(Optional.of(shipment(status)));
            assertEquals(HttpStatus.CONFLICT,
                    assertThrows(ApiException.class, () -> service.requestReturn(1L, new ReturnToStockRequest("Hoàn", 1L), "staff@test")).status());
        }
        verify(shipping, never()).requestReturn(anyLong(), anyLong());
        verifyNoInteractions(notices);
    }

    @Test
    void requestReturnPersistsEscapedPayloadAndRejectsStaleSnapshotOrReturningActions() {
        var form = new ReturnToStockRequest("  Khách từ chối <script>alert(1)</script>  ", 2L);
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("failed")));
        when(shipping.requestReturn(1L, 2L)).thenReturn(1).thenReturn(0);

        service.requestReturn(1L, form, "staff@test");

        var payload = ArgumentCaptor.forClass(String.class);
        verify(notices).gui(eq(5L), eq("order_status"), anyString(), anyString(), payload.capture());
        var json = new ObjectMapper().readTree(payload.getValue());
        assertEquals("delivery_return_requested", json.get("event").asText());
        assertEquals("Khách từ chối <script>alert(1)</script>", json.get("ly_do").asText());
        assertEquals("staff@test", json.get("nguoi_yeu_cau").asText());
        assertEquals(2L, json.get("lan_giao").asLong());

        // Snapshot cũ / cập nhật 0 dòng -> 409, không ghi thêm thông báo.
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> service.requestReturn(1L, form, "staff@test")).status());
        verifyNoMoreInteractions(notices);

        // Khi đang returning: không thể bắt đầu giao hoặc hẹn giao lại.
        when(users.userId("driver@test")).thenReturn(Optional.of(5L));
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("returning")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.start(1L, "driver@test")).status());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.reschedule(1L, new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Hẹn lại", 2L), "staff@test")).status());
    }

    @Test
    void concurrentRequestReturnAllowsOnlyOneWinnerAndOneNotification() throws Exception {
        var status = new AtomicReference<>("failed");
        var noticeCount = new AtomicInteger(0);
        DeliveryRepository atomicRepo = mock(DeliveryRepository.class);
        NotificationService atomicNotices = mock(NotificationService.class);
        when(atomicRepo.shipment(1L)).thenAnswer(inv -> Optional.of(shipment(status.get())));
        when(atomicRepo.requestReturn(1L, 2L)).thenAnswer(inv -> {
            synchronized (status) {
                if (!"failed".equals(status.get())) return 0;
                status.set("returning");
                return 1;
            }
        });
        doAnswer(inv -> {
            noticeCount.incrementAndGet();
            return null;
        }).when(atomicNotices).gui(eq(5L), eq("order_status"), anyString(), anyString(), anyString());

        DeliveryService concurrent = new DeliveryService(atomicRepo, orders, users, new ObjectMapper(), atomicNotices);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var ready = new CountDownLatch(2);
            var go = new CountDownLatch(1);
            Callable<Throwable> run = () -> {
                ready.countDown();
                assertTrue(go.await(5, TimeUnit.SECONDS));
                try {
                    concurrent.requestReturn(1L, new ReturnToStockRequest("Khách không nhận", 2L), "staff@test");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };
            Future<Throwable> f1 = pool.submit(run);
            Future<Throwable> f2 = pool.submit(run);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();
            var results = List.of(Optional.ofNullable(f1.get(5, TimeUnit.SECONDS)), Optional.ofNullable(f2.get(5, TimeUnit.SECONDS)));
            assertEquals(1, results.stream().filter(Optional::isEmpty).count());
            assertEquals(1, results.stream().filter(o -> o.isPresent() && o.get() instanceof ApiException).count());
            assertEquals("returning", status.get());
            assertEquals(1, noticeCount.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void requestReturnRollsBackTransactionWhenNotificationFails() {
        var txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any(TransactionDefinition.class))).thenAnswer(inv -> new SimpleTransactionStatus());
        var proxyFactory = new ProxyFactory(service);
        proxyFactory.addAdvice(new TransactionInterceptor(txManager, new AnnotationTransactionAttributeSource()));
        var proxied = (DeliveryService) proxyFactory.getProxy();

        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("failed")));
        when(shipping.requestReturn(1L, 2L)).thenReturn(1);
        doThrow(new IllegalStateException("notification failed")).when(notices)
                .gui(eq(5L), eq("order_status"), anyString(), anyString(), anyString());

        assertThrows(IllegalStateException.class,
                () -> proxied.requestReturn(1L, new ReturnToStockRequest("Khách bom hàng", 2L), "staff@test"));
        verify(txManager, times(1)).rollback(any(TransactionStatus.class));
        verify(txManager, never()).commit(any());
    }
}

package com.group6.freshfruit.service.delivery;

import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.aop.framework.ProxyFactory;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.service.notification.NotificationService;

class DeliveryHandoverServiceTest {
    private static final Instant ASSIGNED = Instant.parse("2026-12-15T00:00:00Z");

    final DeliveryRepository shipping = mock(DeliveryRepository.class);
    final OrderRepository orders = mock(OrderRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final DeliveryService service = new DeliveryService(shipping, orders, users, new ObjectMapper(), mock(NotificationService.class));

    private static Map<String, Object> shipment(String status, Long staffId, String assignedAt, String handedOverAt) {
        var map = new LinkedHashMap<String, Object>();
        map.put("id", 1L);
        map.put("don_id", 10L);
        map.put("trang_thai", status);
        map.put("nhan_vien_id", staffId);
        map.put("phan_cong_luc", assignedAt);
        map.put("ban_giao_luc", handedOverAt);
        return map;
    }

    @Test
    void handOverRejectsMissingUnassignedDuplicateAndInvalidStates() {
        when(shipping.shipment(99L)).thenReturn(Optional.empty());
        var notFound = assertThrows(ApiException.class, () -> service.handOver(99L, 5L, ASSIGNED));
        assertEquals(HttpStatus.NOT_FOUND, notFound.status());

        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("created", null, null, null)));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.handOver(1L, 5L, ASSIGNED)).status());

        when(shipping.shipment(2L)).thenReturn(Optional.of(shipment("assigned", null, "2026-12-15T00:00:00Z", null)));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.handOver(2L, 5L, ASSIGNED)).status());

        when(shipping.shipment(3L)).thenReturn(Optional.of(shipment("handed_over", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.handOver(3L, 5L, ASSIGNED)).status());

        when(shipping.shipment(4L)).thenReturn(Optional.of(shipment("assigned", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.handOver(4L, 5L, ASSIGNED)).status());

        when(shipping.shipment(5L)).thenReturn(Optional.of(shipment("delivered", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.handOver(5L, 5L, ASSIGNED)).status());

        verify(shipping, never()).handOver(anyLong(), anyLong(), any(Instant.class));
    }

    @Test
    void handOverSucceedsWhenAssignedAndThrowsConflictWhenConcurrentUpdateReturnsZero() {
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("assigned", 5L, "2026-12-15T00:00:00Z", null)));
        when(shipping.handOver(1L, 5L, ASSIGNED)).thenReturn(1).thenReturn(0);

        service.handOver(1L, 5L, ASSIGNED);
        verify(shipping).handOver(1L, 5L, ASSIGNED);

        var conflict = assertThrows(ApiException.class, () -> service.handOver(1L, 5L, ASSIGNED));
        assertEquals(HttpStatus.CONFLICT, conflict.status());
    }

    @Test
    void startBlocksAssignedWrongStaffAndFailedWithoutHandover() {
        when(users.userId("driver@test")).thenReturn(Optional.of(5L));
        when(users.userId("other@test")).thenReturn(Optional.of(6L));

        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("assigned", 5L, "2026-12-15T00:00:00Z", null)));
        var assignedErr = assertThrows(ApiException.class, () -> service.start(1L, "driver@test"));
        assertEquals(HttpStatus.CONFLICT, assignedErr.status());

        when(shipping.shipment(2L)).thenReturn(Optional.of(shipment("handed_over", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        var otherErr = assertThrows(ApiException.class, () -> service.start(2L, "other@test"));
        assertEquals(HttpStatus.NOT_FOUND, otherErr.status());

        when(shipping.shipment(3L)).thenReturn(Optional.of(shipment("failed", 5L, "2026-12-15T00:00:00Z", null)));
        var missingMark = assertThrows(ApiException.class, () -> service.start(3L, "driver@test"));
        assertEquals(HttpStatus.CONFLICT, missingMark.status());

        verify(shipping, never()).startDelivery(anyLong(), anyLong(), anyString());
        verify(shipping, never()).startAttempt(anyLong(), anyLong());
    }

    @Test
    void startAllowsOwnerFromHandedOverAndRescheduledWithPriorHandover() {
        when(users.userId("driver@test")).thenReturn(Optional.of(5L));
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("handed_over", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        when(shipping.startDelivery(1L, 5L, "handed_over")).thenReturn(1);
        when(orders.status(10L)).thenReturn(Optional.of("shipped_out"));
        when(orders.changeStatus(10L, "shipped_out", "delivering", null, 5L)).thenReturn(1);

        service.start(1L, "driver@test");
        verify(shipping).startAttempt(1L, 5L);
        verify(orders).changeStatus(10L, "shipped_out", "delivering", null, 5L);

        when(shipping.shipment(2L)).thenReturn(Optional.of(shipment("rescheduled", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        when(shipping.startDelivery(2L, 5L, "rescheduled")).thenReturn(1);
        when(orders.status(10L)).thenReturn(Optional.of("delivering"));

        service.start(2L, "driver@test");
        verify(shipping).startAttempt(2L, 5L);
        verify(orders, times(2)).status(10L);
        verify(orders, times(2)).ownerOf(10L);
        verifyNoMoreInteractions(orders);
    }

    @Test
    void concurrentHandOverAndConcurrentStartNeverDuplicate() throws Exception {
        var status = new AtomicReference<>("assigned");
        var handedOverAt = new AtomicReference<String>(null);
        var attempts = new AtomicInteger(0);
        var orderStatus = new AtomicReference<>("shipped_out");

        DeliveryRepository atomicRepo = mock(DeliveryRepository.class);
        OrderRepository atomicOrders = mock(OrderRepository.class);
        UserRepository atomicUsers = mock(UserRepository.class);
        when(atomicUsers.userId("driver@test")).thenReturn(Optional.of(5L));
        when(atomicRepo.shipment(1L)).thenAnswer(inv -> Optional.of(shipment(status.get(), 5L, "2026-12-15T00:00:00Z", handedOverAt.get())));
        when(atomicRepo.handOver(1L, 5L, ASSIGNED)).thenAnswer(inv -> {
            synchronized (status) {
                if (!"assigned".equals(status.get()) || handedOverAt.get() != null) return 0;
                status.set("handed_over");
                handedOverAt.set("2026-12-15T01:00:00Z");
                return 1;
            }
        });
        when(atomicRepo.startDelivery(eq(1L), eq(5L), anyString())).thenAnswer(inv -> {
            String from = inv.getArgument(2);
            synchronized (status) {
                if (!from.equals(status.get()) || handedOverAt.get() == null) return 0;
                status.set("in_transit");
                return 1;
            }
        });
        doAnswer(inv -> {
            attempts.incrementAndGet();
            return null;
        }).when(atomicRepo).startAttempt(1L, 5L);
        when(atomicOrders.status(10L)).thenAnswer(inv -> Optional.of(orderStatus.get()));
        when(atomicOrders.changeStatus(10L, "shipped_out", "delivering", null, 5L)).thenAnswer(inv -> {
            orderStatus.set("delivering");
            return 1;
        });

        DeliveryService concurrentService = new DeliveryService(atomicRepo, atomicOrders, atomicUsers, new ObjectMapper(), mock(NotificationService.class));

        // Hai yêu cầu bàn giao đồng thời: chỉ 1 thành công, thời điểm không bị ghi đè.
        var results1 = raceTwo(() -> concurrentService.handOver(1L, 5L, ASSIGNED));
        assertEquals(1, results1.stream().filter(Objects::isNull).count());
        assertEquals(1, results1.stream().filter(ApiException.class::isInstance).count());
        assertEquals("handed_over", status.get());
        assertEquals("2026-12-15T01:00:00Z", handedOverAt.get());

        // Hai yêu cầu bắt đầu giao đồng thời: chỉ 1 thành công, chỉ tạo 1 delivery_attempt.
        var results2 = raceTwo(() -> concurrentService.start(1L, "driver@test"));
        assertEquals(1, results2.stream().filter(Objects::isNull).count());
        assertEquals(1, results2.stream().filter(ApiException.class::isInstance).count());
        assertEquals(1, attempts.get());
        assertEquals("in_transit", status.get());
    }

    @Test
    void startRollsBackTransactionWhenAttemptOrOrderTransitionFails() {
        var txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any(TransactionDefinition.class))).thenAnswer(inv -> new SimpleTransactionStatus());

        var proxyFactory = new ProxyFactory(service);
        proxyFactory.addAdvice(new TransactionInterceptor(txManager, new AnnotationTransactionAttributeSource()));
        var proxied = (DeliveryService) proxyFactory.getProxy();

        when(users.userId("driver@test")).thenReturn(Optional.of(5L));
        when(shipping.shipment(1L)).thenReturn(Optional.of(shipment("handed_over", 5L, "2026-12-15T00:00:00Z", "2026-12-15T01:00:00Z")));
        when(shipping.startDelivery(1L, 5L, "handed_over")).thenReturn(1);

        doThrow(new IllegalStateException("attempt failed")).when(shipping).startAttempt(1L, 5L);
        assertThrows(IllegalStateException.class, () -> proxied.start(1L, "driver@test"));
        verify(txManager, times(1)).rollback(any(TransactionStatus.class));
        verify(txManager, never()).commit(any());

        doNothing().when(shipping).startAttempt(1L, 5L);
        when(orders.status(10L)).thenReturn(Optional.of("shipped_out"));
        when(orders.changeStatus(10L, "shipped_out", "delivering", null, 5L)).thenReturn(0);
        assertThrows(ApiException.class, () -> proxied.start(1L, "driver@test"));
        verify(txManager, times(2)).rollback(any(TransactionStatus.class));
        verify(txManager, never()).commit(any());
    }

    private static List<Throwable> raceTwo(Runnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var ready = new CountDownLatch(2);
            var go = new CountDownLatch(1);
            Callable<Throwable> runner = () -> {
                ready.countDown();
                assertTrue(go.await(5, TimeUnit.SECONDS));
                try {
                    task.run();
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };
            Future<Throwable> f1 = pool.submit(runner);
            Future<Throwable> f2 = pool.submit(runner);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();
            return listOfNullable(f1.get(5, TimeUnit.SECONDS), f2.get(5, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    private static <T> List<T> listOfNullable(T a, T b) {
        var list = new ArrayList<T>(2);
        list.add(a);
        list.add(b);
        return list;
    }
}

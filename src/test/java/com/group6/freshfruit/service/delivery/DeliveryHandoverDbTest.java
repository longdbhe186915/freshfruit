package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.delivery.RescheduleDeliveryRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import com.group6.freshfruit.service.notification.NotificationService;

@Tag("db")
@SpringBootTest
@Transactional
class DeliveryHandoverDbTest {

    @Autowired JdbcClient jdbc;
    @Autowired DeliveryService delivery;
    @Autowired DeliveryRepository shipping;
    @Autowired PlatformTransactionManager txManager;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean NotificationService notifications;

    private record Fixture(long orderId, long shipmentId, long driverId, String driverEmail, long otherId, String otherEmail) {}

    private Instant assignedAt(long id) {
        return jdbc.sql("SELECT DATE_FORMAT(assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id=?")
                .param(id).query(String.class).optional().map(Instant::parse).orElse(Instant.EPOCH);
    }
    private void handOver(Fixture f) {
        delivery.handOver(f.shipmentId(), f.driverId(), assignedAt(f.shipmentId()));
    }

    private Fixture createFixture() {
        long shop = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        long customer = jdbc.sql("SELECT id FROM users WHERE email = 'khach@freshfruit.test'").query(Long.class).single();
        long driverId = jdbc.sql("SELECT id FROM users WHERE email = 'giaohang@freshfruit.test'").query(Long.class).single();
        String key = UUID.randomUUID().toString().replace("-", "");
        String otherEmail = "driver-" + key.substring(0, 8) + "@freshfruit.test";
        var otherKey = new GeneratedKeyHolder();
        String otherPhone = String.format("098%07d", java.util.concurrent.ThreadLocalRandom.current().nextInt(10_000_000));
        jdbc.sql("""
                INSERT INTO users (shop_id, full_name, email, phone, password_hash, status_code)
                VALUES (?, 'Shipper Phụ Test', ?, ?, '$2a$12$testHashNotUsedForLogin000000000000000000000000000000', 'active')
                """).params(shop, otherEmail, otherPhone).update(otherKey);
        long otherId = otherKey.getKey().longValue();
        jdbc.sql("INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE code = 'delivery_staff'").param(otherId).update();
        long zone = jdbc.sql("SELECT id FROM delivery_zones WHERE shop_id = ? ORDER BY id LIMIT 1").param(shop).query(Long.class).single();
        long variant = jdbc.sql("SELECT id FROM product_variants ORDER BY id LIMIT 1").query(Long.class).single();

        var orderKey = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO orders (shop_id, order_no, user_id, ship_to_name, ship_to_phone, ship_to_line, zone_id,
                    delivery_date, ship_fee_snapshot, status_code, payment_method_code, payment_status_code, idempotency_key)
                VALUES (?, ?, ?, 'Khách Test', '0900000099', '1 Phố Test', ?, CURRENT_DATE, 0, 'shipped_out', 'cod', 'unpaid', ?)
                """).params(shop, "TEST-BG-" + key.substring(0, 12), customer, zone, key).update(orderKey);
        long orderId = orderKey.getKey().longValue();
        jdbc.sql("INSERT INTO order_items (order_id, variant_id, quantity, unit_price_snapshot, net_paid_snapshot) VALUES (?, ?, 1, 50000, 50000)")
                .params(orderId, variant).update();
        long shipmentId = shipping.insertShipment(orderId, "VD-BG-" + key.substring(0, 12));
        return new Fixture(orderId, shipmentId, driverId, "giaohang@freshfruit.test", otherId, otherEmail);
    }

    @Test
    void handOverSetsDbTimestampPreservesAssigneeAndBlocksDuplicate() {
        var f = createFixture();
        // Chưa phân công (created) không bàn giao được.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> handOver(f)).status());
        assertEquals(0, shipping.handOver(f.shipmentId(), f.driverId(), assignedAt(f.shipmentId())));

        delivery.assign(f.shipmentId(), f.driverId());
        String assignedAt = jdbc.sql("SELECT DATE_FORMAT(assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id = ?")
                .param(f.shipmentId()).query(String.class).single();
        assertNotNull(assignedAt);
        assertNull(jdbc.sql("SELECT handed_over_at FROM shipments WHERE id = ?").param(f.shipmentId()).query(Timestamp.class).optional().orElse(null));

        handOver(f);

        var row = jdbc.sql("""
                SELECT status_code, delivery_staff_id,
                       DATE_FORMAT(assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS phan_cong_luc,
                       DATE_FORMAT(handed_over_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS ban_giao_luc
                FROM shipments WHERE id = ?""").param(f.shipmentId()).query().singleRow();
        assertEquals("handed_over", row.get("status_code"));
        assertEquals(f.driverId(), ((Number) row.get("delivery_staff_id")).longValue());
        assertEquals(assignedAt, row.get("phan_cong_luc"));
        String handedOverAt = (String) row.get("ban_giao_luc");
        assertNotNull(handedOverAt);
        assertTrue(handedOverAt.compareTo(assignedAt) >= 0);

        // Đã bàn giao: không cho đổi người và không cho bàn giao trùng / ghi đè thời điểm.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> delivery.assign(f.shipmentId(), f.otherId())).status());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> handOver(f)).status());
        assertEquals(0, shipping.handOver(f.shipmentId(), f.driverId(), assignedAt(f.shipmentId())));
        assertEquals(handedOverAt, jdbc.sql("SELECT DATE_FORMAT(handed_over_at, '%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id = ?")
                .param(f.shipmentId()).query(String.class).single());
    }

    @Test
    void staleConfirmationCannotHandOverAfterReassignmentEvenBackToSameDriver() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());
        // Mốc cũ cố định để test không phụ thuộc hai lần phân công có cùng mili giây hay không.
        jdbc.sql("UPDATE shipments SET assigned_at=TIMESTAMPADD(SECOND,-2,NOW(3)) WHERE id=?")
                .param(f.shipmentId()).update();
        Instant seenByWarehouse = assignedAt(f.shipmentId());

        delivery.assign(f.shipmentId(), f.otherId());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.handOver(f.shipmentId(), f.driverId(), seenByWarehouse)).status());
        var afterChange = shipping.shipment(f.shipmentId()).orElseThrow();
        assertEquals("assigned", afterChange.get("trang_thai"));
        assertEquals(f.otherId(), ((Number) afterChange.get("nhan_vien_id")).longValue());
        assertNull(afterChange.get("ban_giao_luc"));

        delivery.assign(f.shipmentId(), f.driverId());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.handOver(f.shipmentId(), f.driverId(), seenByWarehouse)).status());
        assertNull(shipping.shipment(f.shipmentId()).orElseThrow().get("ban_giao_luc"));

        // Tải lại đúng phân công mới thì xác nhận được, giữ nguyên nhân viên và assigned_at.
        Instant fresh = assignedAt(f.shipmentId());
        delivery.handOver(f.shipmentId(), f.driverId(), fresh);
        assertEquals("handed_over", shipping.shipment(f.shipmentId()).orElseThrow().get("trang_thai"));
        assertEquals(fresh, assignedAt(f.shipmentId()));
    }

    @Test
    void startBlocksAssignedAllowsOwnerAfterHandOverBlocksOtherAndRetriesFromFailed() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());

        // Chưa bàn giao (assigned): chặn 409, không tạo lần giao, giữ đơn shipped_out.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.driverEmail())).status());
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id = ?").param(f.shipmentId()).query(Long.class).single());
        assertEquals("shipped_out", jdbc.sql("SELECT status_code FROM orders WHERE id = ?").param(f.orderId()).query(String.class).single());

        handOver(f);

        // Người khác không được bắt đầu.
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.otherEmail())).status());
        assertEquals("handed_over", jdbc.sql("SELECT status_code FROM shipments WHERE id = ?").param(f.shipmentId()).query(String.class).single());

        // Đúng người bắt đầu từ handed_over: tạo đúng 1 lần giao, đơn chuyển delivering.
        delivery.start(f.shipmentId(), f.driverEmail());
        assertEquals("in_transit", jdbc.sql("SELECT status_code FROM shipments WHERE id = ?").param(f.shipmentId()).query(String.class).single());
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id = ?").param(f.shipmentId()).query(Long.class).single());
        assertEquals("delivering", jdbc.sql("SELECT status_code FROM orders WHERE id = ?").param(f.orderId()).query(String.class).single());

        // Bắt đầu lần nữa khi đang in_transit -> 409, không tạo thêm lần giao.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.driverEmail())).status());
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id = ?").param(f.shipmentId()).query(Long.class).single());

        // Giao thất bại -> failed -> giao lại tạo attempt thứ 2, giữ delivering.
        delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "customer_absent", null, "Khách bận", null), f.driverEmail());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.driverEmail())).status());
        var previous = shipping.attempts(f.shipmentId());
        delivery.reschedule(f.shipmentId(), new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Khách hẹn chiều", 1L), "staff@freshfruit.test");
        assertEquals("rescheduled", shipping.shipment(f.shipmentId()).orElseThrow().get("trang_thai"));
        assertEquals(previous, shipping.attempts(f.shipmentId()), "Không sửa ghi chú/lịch sử/COD cũ");
        assertEquals(1, shipping.schedulingHistory(f.shipmentId()).size());
        assertEquals("Khách hẹn chiều", shipping.schedulingHistory(f.shipmentId()).getFirst().get("ly_do"));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.reschedule(f.shipmentId(), new RescheduleDeliveryRequest(Instant.now().plusSeconds(7200), "Trùng", 1L), "staff@test")).status());
        assertEquals(0, shipping.startDelivery(f.shipmentId(), f.driverId(), "rescheduled"), "DB chặn trước giờ");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.driverEmail())).status());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.otherEmail())).status());
        // Tiến giờ hẹn trên fixture rollback thay vì chờ thời gian thật.
        jdbc.sql("UPDATE shipments SET rescheduled_at=TIMESTAMPADD(SECOND,-1,NOW(3)) WHERE id=?").param(f.shipmentId()).update();
        delivery.start(f.shipmentId(), f.driverEmail());
        assertEquals("in_transit", jdbc.sql("SELECT status_code FROM shipments WHERE id = ?").param(f.shipmentId()).query(String.class).single());
        assertEquals(2L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id = ?").param(f.shipmentId()).query(Long.class).single());
        assertEquals("delivering", jdbc.sql("SELECT status_code FROM orders WHERE id = ?").param(f.orderId()).query(String.class).single());
        delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "other", null, "Lần hai", null), f.driverEmail());
        assertEquals(0, shipping.reschedule(f.shipmentId(), 1L, Instant.now().plusSeconds(3600)), "Snapshot lần giao cũ không hẹn lại được");
        delivery.reschedule(f.shipmentId(), new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Hẹn lần ba", 2L), "staff@test");
        assertEquals(2, shipping.schedulingHistory(f.shipmentId()).size());
    }

    @Test
    void startBlocksFailedShipmentWithoutPriorHandoverTimestamp() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());
        handOver(f);
        delivery.start(f.shipmentId(), f.driverEmail());
        delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "other", null, "Hẹn lại", null), f.driverEmail());

        // Xóa dấu bàn giao trên fixture test để kiểm tra rule giao lại bắt buộc có dấu bàn giao hợp lệ.
        jdbc.sql("UPDATE shipments SET handed_over_at = NULL WHERE id = ?").param(f.shipmentId()).update();

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.driverEmail())).status());
        assertEquals(0, shipping.startDelivery(f.shipmentId(), f.driverId(), "failed"));
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id = ?").param(f.shipmentId()).query(Long.class).single());
    }

    @Test
    void startMarksTransactionRollbackOnlyWhenAttemptInsertFailsInDb() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());
        handOver(f);
        // Chèn sẵn một attempt chưa đóng để open_attempt_guard buộc INSERT lần giao thất bại.
        shipping.startAttempt(f.shipmentId(), f.driverId());

        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            assertFalse(status.isRollbackOnly());
            assertThrows(DataAccessException.class, () -> delivery.start(f.shipmentId(), f.driverEmail()));
            assertTrue(status.isRollbackOnly());
        });
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id = ?").param(f.shipmentId()).query(Long.class).single());
    }

    @Test
    void codValidationKeepsAttemptOpenThenRecordsExactAmountOnce() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());
        handOver(f);
        delivery.start(f.shipmentId(), f.driverEmail());
        long noticeCount = jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id=(SELECT user_id FROM orders WHERE id=?)")
                .param(f.orderId()).query(Long.class).single();
        for (java.math.BigDecimal amount : java.util.Arrays.asList(null, new java.math.BigDecimal("-1"),
                new java.math.BigDecimal("49999"), new java.math.BigDecimal("50001"))) {
            assertEquals("cod_thu", assertThrows(ApiException.class, () -> delivery.finish(f.shipmentId(),
                    new CompleteDeliveryRequest("success", null, java.util.List.of("/uploads/proof.webp"), null, amount), f.driverEmail())).field());
            assertEquals("in_transit", shipping.shipment(f.shipmentId()).orElseThrow().get("trang_thai"));
            assertEquals("delivering", jdbc.sql("SELECT status_code FROM orders WHERE id=?").param(f.orderId()).query(String.class).single());
            assertEquals("unpaid", jdbc.sql("SELECT payment_status_code FROM orders WHERE id=?").param(f.orderId()).query(String.class).single());
            assertNull(shipping.attempts(f.shipmentId()).getFirst().get("cod_thu"));
            assertNull(shipping.attempts(f.shipmentId()).getFirst().get("ket_thuc"));
        }
        assertEquals(noticeCount, jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id=(SELECT user_id FROM orders WHERE id=?)")
                .param(f.orderId()).query(Long.class).single());
        var good = new CompleteDeliveryRequest("success", null, java.util.List.of("/uploads/proof.webp"), "Đã thu đủ", new java.math.BigDecimal("50000.00"));
        delivery.finish(f.shipmentId(), good, f.driverEmail());
        assertEquals("delivered", shipping.shipment(f.shipmentId()).orElseThrow().get("trang_thai"));
        assertEquals("paid", jdbc.sql("SELECT payment_status_code FROM orders WHERE id=?").param(f.orderId()).query(String.class).single());
        assertEquals(0, ((java.math.BigDecimal) shipping.attempts(f.shipmentId()).getFirst().get("cod_thu")).compareTo(good.cod_thu()));
        assertThrows(ApiException.class, () -> delivery.finish(f.shipmentId(), good, f.driverEmail()));
        assertEquals(1, shipping.attempts(f.shipmentId()).size());
        assertEquals(noticeCount + 1, jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id=(SELECT user_id FROM orders WHERE id=?)")
                .param(f.orderId()).query(Long.class).single());
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void rescheduleRollsBackWhenPersistingNotificationFails() {
        var shipmentId = new java.util.concurrent.atomic.AtomicLong();
        assertThrows(org.springframework.transaction.UnexpectedRollbackException.class, () ->
                new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                    var f = createFixture(); shipmentId.set(f.shipmentId());
                    delivery.assign(f.shipmentId(), f.driverId()); handOver(f);
                    delivery.start(f.shipmentId(), f.driverEmail());
                    delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "other", null, "Không đổi ghi chú này", null), f.driverEmail());
                    org.mockito.Mockito.doThrow(new IllegalStateException("notification unavailable"))
                            .when(notifications).gui(org.mockito.ArgumentMatchers.eq(f.driverId()), org.mockito.ArgumentMatchers.eq("order_status"),
                                    org.mockito.ArgumentMatchers.startsWith("Lịch giao lại"), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
                    assertThrows(IllegalStateException.class, () -> delivery.reschedule(f.shipmentId(),
                            new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Khách hẹn lại", 1L), "staff@test"));
                    assertTrue(tx.isRollbackOnly());
                }));
        assertTrue(shipmentId.get() > 0);
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM shipments WHERE id=?").param(shipmentId.get()).query(Long.class).single());
        assertTrue(shipping.schedulingHistory(shipmentId.get()).isEmpty());
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void finishRollsBackWhenOrderTransitionFailsAfterAttemptWasClosed() {
        var orderId = new java.util.concurrent.atomic.AtomicLong();
        var shipmentId = new java.util.concurrent.atomic.AtomicLong();
        assertThrows(org.springframework.transaction.UnexpectedRollbackException.class, () ->
                new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                    var f = createFixture();
                    orderId.set(f.orderId()); shipmentId.set(f.shipmentId());
                    delivery.assign(f.shipmentId(), f.driverId());
                    handOver(f);
                    delivery.start(f.shipmentId(), f.driverEmail());
                    jdbc.sql("UPDATE orders SET status_code='completed' WHERE id=?").param(f.orderId()).update();
                    var form = new CompleteDeliveryRequest("success", null, java.util.List.of("/uploads/proof.webp"), null, new java.math.BigDecimal("50000"));
                    assertThrows(ApiException.class, () -> delivery.finish(f.shipmentId(), form, f.driverEmail()));
                    assertTrue(tx.isRollbackOnly());
                }));
        assertTrue(orderId.get() > 0);
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM orders WHERE id=?").param(orderId.get()).query(Long.class).single());
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM delivery_attempts WHERE shipment_id=?").param(shipmentId.get()).query(Long.class).single());
    }

    @Test
    void requestReturnTransitionsFailedToReturningPreservesHistoryAndBlocksFurtherDelivery() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());
        handOver(f);
        // Không thể yêu cầu hoàn khi chưa failed (handed_over).
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Chưa giao", 1L), "staff@freshfruit.test")).status());

        delivery.start(f.shipmentId(), f.driverEmail());
        // Không thể yêu cầu hoàn khi đang giao (in_transit).
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Đang giao", 1L), "staff@freshfruit.test")).status());

        delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "customer_absent", null, "Lần 1 vắng", null), f.driverEmail());
        delivery.reschedule(f.shipmentId(), new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Hẹn chiều", 1L), "staff@freshfruit.test");
        // Không thể yêu cầu hoàn khi đang rescheduled.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Đang hẹn", 1L), "staff@freshfruit.test")).status());

        jdbc.sql("UPDATE shipments SET rescheduled_at=TIMESTAMPADD(SECOND,-1,NOW(3)) WHERE id=?").param(f.shipmentId()).update();
        delivery.start(f.shipmentId(), f.driverEmail());
        delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "refused", null, "Khách từ chối lần 2", null), f.driverEmail());

        // Snapshot lần giao cũ (1) phải bị chặn 409.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Snapshot cũ", 1L), "staff@freshfruit.test")).status());
        assertEquals(0, shipping.requestReturn(f.shipmentId(), 1L));

        var attemptsBefore = shipping.attempts(f.shipmentId());
        long driverNoticeBefore = jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id=?").param(f.driverId()).query(Long.class).single();

        delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Khách từ chối hai lần", 2L), "staff@freshfruit.test");

        var row = jdbc.sql("SELECT status_code, delivery_staff_id, returned_at FROM shipments WHERE id=?")
                .param(f.shipmentId()).query().singleRow();
        assertEquals("returning", row.get("status_code"));
        assertEquals(f.driverId(), ((Number) row.get("delivery_staff_id")).longValue());
        assertNull(row.get("returned_at"));
        assertEquals("delivering", jdbc.sql("SELECT status_code FROM orders WHERE id=?").param(f.orderId()).query(String.class).single());
        assertEquals("unpaid", jdbc.sql("SELECT payment_status_code FROM orders WHERE id=?").param(f.orderId()).query(String.class).single());
        assertEquals(attemptsBefore, shipping.attempts(f.shipmentId()), "Giữ nguyên lịch sử lần giao, ghi chú và COD");
        assertEquals(driverNoticeBefore + 1, jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id=?").param(f.driverId()).query(Long.class).single());

        // Kiểm tra đọc lại trên API chi tiết cho kho và người giao.
        var detailShop = (java.util.Map<?, ?>) delivery.detailForShop(f.shipmentId()).get("van_don");
        var detailStaff = (java.util.Map<?, ?>) delivery.detailForStaff(f.shipmentId(), f.driverEmail()).get("van_don");
        for (var info : java.util.List.of(detailShop, detailStaff)) {
            assertEquals("returning", info.get("trang_thai"));
            assertEquals("Khách từ chối hai lần", info.get("yeu_cau_hoan_ly_do"));
            assertEquals("staff@freshfruit.test", info.get("yeu_cau_hoan_boi"));
            assertNotNull(info.get("yeu_cau_hoan_luc"));
            assertTrue(info.get("yeu_cau_hoan_luc").toString().endsWith("Z"));
            assertNull(info.get("hoan_kho_luc"));
        }

        // Trùng yêu cầu hoàn, bắt đầu giao hoặc hẹn giao lại khi returning đều phải trả 409.
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Trùng", 2L), "staff@freshfruit.test")).status());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.start(f.shipmentId(), f.driverEmail())).status());
        assertEquals(0, shipping.startDelivery(f.shipmentId(), f.driverId(), "returning"));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.reschedule(f.shipmentId(), new RescheduleDeliveryRequest(Instant.now().plusSeconds(3600), "Hẹn lại", 2L), "staff@freshfruit.test")).status());
        assertEquals(0, shipping.reschedule(f.shipmentId(), 2L, Instant.now().plusSeconds(3600)));
    }

    @Test
    void requestReturnRejectsDeliveredShipment() {
        var f = createFixture();
        delivery.assign(f.shipmentId(), f.driverId());
        handOver(f);
        delivery.start(f.shipmentId(), f.driverEmail());
        delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("success", null, java.util.List.of("/uploads/proof.webp"), null, new java.math.BigDecimal("50000")), f.driverEmail());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> delivery.requestReturn(f.shipmentId(), new ReturnToStockRequest("Đã giao", 1L), "staff@freshfruit.test")).status());
        assertEquals(0, shipping.requestReturn(f.shipmentId(), 1L));
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void requestReturnRollsBackWhenPersistingNotificationFails() {
        var orderId = new java.util.concurrent.atomic.AtomicLong();
        var shipmentId = new java.util.concurrent.atomic.AtomicLong();
        assertThrows(org.springframework.transaction.UnexpectedRollbackException.class, () ->
                new TransactionTemplate(txManager).executeWithoutResult(tx -> {
                    var f = createFixture();
                    orderId.set(f.orderId());
                    shipmentId.set(f.shipmentId());
                    delivery.assign(f.shipmentId(), f.driverId());
                    handOver(f);
                    delivery.start(f.shipmentId(), f.driverEmail());
                    delivery.finish(f.shipmentId(), new CompleteDeliveryRequest("failed", "refused", null, "Giữ nguyên ghi chú cũ", null), f.driverEmail());
                    org.mockito.Mockito.doThrow(new IllegalStateException("notification failed"))
                            .when(notifications).gui(org.mockito.ArgumentMatchers.eq(f.driverId()), org.mockito.ArgumentMatchers.eq("order_status"),
                                    org.mockito.ArgumentMatchers.startsWith("Yêu cầu hoàn kho"), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
                    assertThrows(IllegalStateException.class, () -> delivery.requestReturn(f.shipmentId(),
                            new ReturnToStockRequest("Hoàn hàng", 1L), "staff@freshfruit.test"));
                    assertTrue(tx.isRollbackOnly());
                }));
        assertTrue(shipmentId.get() > 0);
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM shipments WHERE id=?").param(shipmentId.get()).query(Long.class).single());
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM orders WHERE id=?").param(orderId.get()).query(Long.class).single());
    }
}

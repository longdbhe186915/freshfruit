package com.group6.freshfruit.service.complaint;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.delivery.DeliveryRepository;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.group6.freshfruit.dto.complaint.BoSungKhieuNaiRequest;
import com.group6.freshfruit.dto.complaint.TaoKhieuNaiRequest;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.refund.ApproveRefundRequest;
import com.group6.freshfruit.dto.refund.ConfirmRefundRequest;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.order.OrderService;
import com.group6.freshfruit.service.refund.RefundService;

@SpringBootTest
@Tag("db")
@Transactional
class KhieuNaiLuongTest {
    @Autowired JdbcClient db;
    @Autowired KhieuNaiService claims;
    @Autowired OrderService orders;
    @Autowired DeliveryService delivery;
    @Autowired DeliveryRepository shipping;
    @Autowired RefundService refunds;
    @Autowired PlatformTransactionManager txManager;
    @MockitoSpyBean NotificationService notices;
    static final String CUSTOMER = "khach@freshfruit.test", OWNER = "shopowner@freshfruit.test", DRIVER = "giaohang@freshfruit.test";

    long n(String sql, Object... args) { return db.sql(sql).params(args).query(Long.class).single(); }
    void exec(String sql, Object... args) { db.sql(sql).params(args).update(); }
    long insert(String sql, Object... args) {
        var key = new GeneratedKeyHolder(); db.sql(sql).params(args).update(key); return key.getKey().longValue();
    }
    record Fixture(long order, long item, long shop) {}
    Fixture fixture(boolean delivered) {
        String key = UUID.randomUUID().toString().replace("-","");
        long shop = n("SELECT id FROM shops ORDER BY id LIMIT 1"), customer = n("SELECT id FROM users WHERE email=?",CUSTOMER);
        long zone = n("SELECT id FROM delivery_zones WHERE shop_id=? ORDER BY id LIMIT 1",shop);
        long sku = n("SELECT id FROM product_variants ORDER BY id LIMIT 1");
        long order = insert("""
            INSERT INTO orders(shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,
                delivery_date,ship_fee_snapshot,status_code,payment_method_code,payment_status_code,idempotency_key)
            VALUES(?,?,?,'Khách Test','0900000099','Địa chỉ Test',?,CURRENT_DATE,0,'shipped_out','cod','unpaid',?)
            """,shop,"TEST-KN-"+key.substring(0,12),customer,zone,key);
        long item = insert("INSERT INTO order_items(order_id,variant_id,quantity,unit_price_snapshot,net_paid_snapshot) VALUES(?,?,3,50000,150000)",order,sku);
        long shipment = shipping.insertShipment(order,"TEST-KN-VD-"+key.substring(0,12));
        long driver = n("SELECT id FROM users WHERE email=?",DRIVER);
        delivery.assign(shipment,driver);
        Instant at = Instant.parse(db.sql("SELECT DATE_FORMAT(assigned_at,'%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id=?").param(shipment).query(String.class).single());
        delivery.handOver(shipment,driver,at); delivery.start(shipment,DRIVER);
        if (delivered) delivery.finish(shipment,new CompleteDeliveryRequest("success",null,List.of("/images/hero-fruit-basket.webp"),null,new BigDecimal("150000")),DRIVER);
        return new Fixture(order,item,shop);
    }
    TaoKhieuNaiRequest form(Fixture f, String reason, List<String> photos) {
        return new TaoKhieuNaiRequest(f.order,reason,"Một hộp không đúng mô tả",List.of(new TaoKhieuNaiRequest.Dong(f.item,1)),photos);
    }
    @SuppressWarnings("unchecked")
    Map<String,Object> info(long id) { return (Map<String,Object>)claims.customerDetail(id,CUSTOMER).get("khieu_nai"); }

    @Test void createReadOwnershipDuplicateAndWithdrawAreBackedByDb() {
        var f = fixture(true);
        long id = claims.create(form(f,"other",List.of()),CUSTOMER);
        assertEquals("submitted",info(id).get("trang_thai"));
        assertTrue(claims.mine(CUSTOMER).stream().anyMatch(c -> ((Number)c.get("id")).longValue() == id));
        assertEquals(1,n("SELECT COUNT(*) FROM complaint_items WHERE complaint_id=?",id));
        assertEquals(1,n("SELECT COUNT(*) FROM complaint_events WHERE complaint_id=? AND event_type_code='submitted'",id));
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ApiException.class,() -> claims.customerDetail(id,DRIVER)).status());
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ApiException.class,() -> claims.withdraw(id,DRIVER)).status());
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ApiException.class,() -> claims.create(form(f,"other",List.of()),DRIVER)).status());
        assertEquals(HttpStatus.CONFLICT,assertThrows(ApiException.class,() -> claims.create(form(f,"other",List.of()),CUSTOMER)).status());
        assertEquals(1,n("SELECT COUNT(*) FROM complaints WHERE order_id=?",f.order));
        claims.withdraw(id,CUSTOMER);
        assertEquals("withdrawn",info(id).get("trang_thai"));
        assertEquals(0,n("SELECT blocks_new_claim FROM complaint_items WHERE complaint_id=?",id));
        long retry = claims.create(form(f,"other",List.of()),CUSTOMER);
        assertNotEquals(id,retry);
    }
    @Test void ownerRequestsSupplementThenRefundCompletesTheRealComplaintHistory() {
        var f = fixture(true); long id = claims.create(form(f,"missing",List.of()),CUSTOMER);
        assertThrows(ApiException.class,() -> claims.supplement(id,new BoSungKhieuNaiRequest("Bổ sung sớm",List.of()),CUSTOMER));
        claims.process(id,"tiep-nhan",null,OWNER);
        claims.process(id,"yeu-cau-bo-sung","Cho shop biết hộp nào bị thiếu.",OWNER);
        assertEquals("awaiting_customer",info(id).get("trang_thai"));
        claims.supplement(id,new BoSungKhieuNaiRequest("Thiếu một hộp trong combo giao đến.",List.of()),CUSTOMER);
        assertEquals("reviewing",info(id).get("trang_thai"));
        long refund = refunds.approve(new ApproveRefundRequest(f.order,id,new BigDecimal("50000"),"Hoàn phần hàng thiếu"),OWNER);
        assertEquals("compensating",info(id).get("trang_thai"));
        assertThrows(ApiException.class,() -> claims.withdraw(id,CUSTOMER));
        refunds.complete(refund,new ConfirmRefundRequest("TEST-FT-KN","https://example.test/proof.png"),OWNER);
        assertEquals("resolved",info(id).get("trang_thai"));
        assertEquals(new BigDecimal("50000.00"),info(id).get("so_tien_hoan"));
        assertEquals(6,n("SELECT COUNT(*) FROM complaint_events WHERE complaint_id=?",id));
        assertEquals(1,n("SELECT COUNT(*) FROM complaint_events WHERE complaint_id=? AND event_type_code='compensation'",id));
        assertThrows(ApiException.class,() -> claims.process(id,"tu-choi","Đã hoàn",OWNER));
    }
    @Test void invalidQuantitiesWrongLinesUndeliveredAndConfiguredExpiryDoNotCreateClaims() {
        var f = fixture(true);
        var other = fixture(true);
        var pending = fixture(false);
        assertThrows(ApiException.class,() -> claims.create(new TaoKhieuNaiRequest(f.order,"other","Sai số lượng",List.of(new TaoKhieuNaiRequest.Dong(f.item,4)),List.of()),CUSTOMER));
        assertThrows(ApiException.class,() -> claims.create(new TaoKhieuNaiRequest(f.order,"other","Dòng sai đơn",List.of(new TaoKhieuNaiRequest.Dong(other.item,1)),List.of()),CUSTOMER));
        assertThrows(ApiException.class,() -> claims.create(new TaoKhieuNaiRequest(f.order,"other","Dòng trùng",List.of(new TaoKhieuNaiRequest.Dong(f.item,1),new TaoKhieuNaiRequest.Dong(f.item,1)),List.of()),CUSTOMER));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ApiException.class,() -> claims.create(form(pending,"other",List.of()),CUSTOMER)).status());
        // Cấu hình chỉ đổi trong fixture rollback; không sửa lịch sử đơn để giả thời gian.
        exec("UPDATE app_settings SET value_text='0' WHERE shop_id=? AND setting_key='complaint_window_hours'",f.shop);
        assertEquals(HttpStatus.CONFLICT,assertThrows(ApiException.class,() -> claims.create(form(f,"other",List.of()),CUSTOMER)).status());
        assertEquals(0,n("SELECT COUNT(*) FROM complaints WHERE order_id=?",f.order));
    }
    @Test void damagedRequiresRealOwnUploadsAndRejectsFakeImages() throws Exception {
        var f = fixture(true);
        assertEquals("anh",assertThrows(ApiException.class,() -> claims.create(form(f,"damaged",List.of()),CUSTOMER)).field());
        assertThrows(ApiException.class,() -> claims.upload(new MockMultipartFile("file","fake.jpg","image/jpeg","<script>fake</script>".getBytes()),CUSTOMER));
        assertThrows(ApiException.class,() -> claims.upload(new MockMultipartFile("file","big.png","image/png",new byte[5*1024*1024+1]),CUSTOMER));
        byte[] png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aO5sAAAAASUVORK5CYII=");
        String own = claims.upload(new MockMultipartFile("file","photo.png","image/png",png),CUSTOMER);
        String foreign = claims.upload(new MockMultipartFile("file","photo.png","image/png",png),DRIVER);
        try {
            assertThrows(ApiException.class,() -> claims.create(form(f,"damaged",List.of(foreign)),CUSTOMER));
            long id = claims.create(form(f,"damaged",List.of(own)),CUSTOMER);
            assertEquals(List.of(own),info(id).get("anh"));
        } finally {
            Files.deleteIfExists(Path.of(own.substring(1))); Files.deleteIfExists(Path.of(foreign.substring(1)));
        }
    }
    @Test void rejectedClaimReleasesItsLineButPreservesReasonAndEvents() {
        var f = fixture(true); long id = claims.create(form(f,"other",List.of()),CUSTOMER);
        assertThrows(ApiException.class,() -> claims.process(id,"tu-choi"," ",OWNER));
        claims.process(id,"tu-choi","Ảnh và thông tin chưa xác định được vấn đề.",OWNER);
        assertEquals("rejected",info(id).get("trang_thai"));
        assertNotNull(info(id).get("xu_ly_luc"));
        assertEquals(0,n("SELECT blocks_new_claim FROM complaint_items WHERE complaint_id=?",id));
        assertEquals(2,n("SELECT COUNT(*) FROM complaint_events WHERE complaint_id=?",id));
    }
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void allComplaintWritesRollbackWhenShopNotificationFails() {
        var order = new java.util.concurrent.atomic.AtomicLong();
        assertThrows(org.springframework.transaction.UnexpectedRollbackException.class,() -> new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            var f = fixture(true); order.set(f.order);
            doThrow(new IllegalStateException("notification unavailable")).when(notices).guiChoVaiTro(eq("shop_owner"),eq("order_status"),anyString(),anyString(),anyString());
            assertThrows(IllegalStateException.class,() -> claims.create(form(f,"other",List.of()),CUSTOMER));
            assertTrue(tx.isRollbackOnly());
        }));
        assertTrue(order.get() > 0);
        assertEquals(0,n("SELECT COUNT(*) FROM orders WHERE id=?",order.get()));
        assertEquals(0,n("SELECT COUNT(*) FROM complaints WHERE order_id=?",order.get()));
    }

    @SuppressWarnings("unchecked")
    Map<String,Object> orderComplaintInfo(long orderId, String email) {
        return (Map<String,Object>) orders.detailForCustomer(orderId, email).get("khieu_nai");
    }

    @Test
    void orderDetailShowsUndeliveredRuleDeliveredWindowFixedOnCompletedAndDynamicHours() throws Exception {
        var pending = fixture(false);
        var pendingInfo = orderComplaintInfo(pending.order, CUSTOMER);
        int configuredHours = db.sql("SELECT fn_setting_int(?, 'complaint_window_hours')").param(pending.shop).query(Integer.class).single();
        assertEquals("CHUA_GIAO", pendingInfo.get("trang_thai_thoi_han"));
        assertEquals(configuredHours, ((Number) pendingInfo.get("so_gio")).intValue());
        assertEquals(false, pendingInfo.get("du_dieu_kien"));
        assertNull(pendingInfo.get("giao_thanh_cong_luc"));
        assertNull(pendingInfo.get("han_khieu_nai"));
        assertTrue(pendingInfo.get("ly_do").toString().contains(configuredHours + " giờ"));

        var f = fixture(true);
        var deliveredInfo = orderComplaintInfo(f.order, CUSTOMER);
        assertEquals("CON_HAN", deliveredInfo.get("trang_thai_thoi_han"));
        assertEquals(true, deliveredInfo.get("du_dieu_kien"));
        String deliveredAt = deliveredInfo.get("giao_thanh_cong_luc").toString();
        String deadline = deliveredInfo.get("han_khieu_nai").toString();
        assertTrue(deliveredAt.endsWith("Z"));
        assertTrue(deadline.endsWith("Z"));
        assertEquals(Instant.parse(deliveredAt).plus(java.time.Duration.ofHours(configuredHours)), Instant.parse(deadline));

        // Khách xác nhận hoàn tất muộn hơn không làm tính lại hoặc gia hạn mốc khiếu nại.
        Thread.sleep(20);
        orders.confirmReceived(f.order, CUSTOMER);
        var completedDetail = orders.detailForCustomer(f.order, CUSTOMER);
        assertEquals("completed", completedDetail.get("trang_thai"));
        @SuppressWarnings("unchecked")
        var completedInfo = (Map<String,Object>) completedDetail.get("khieu_nai");
        assertEquals("CON_HAN", completedInfo.get("trang_thai_thoi_han"));
        assertEquals(deliveredAt, completedInfo.get("giao_thanh_cong_luc"));
        assertEquals(deadline, completedInfo.get("han_khieu_nai"));

        // Đổi cấu hình số giờ thì cả đơn chưa giao và đã giao cập nhật theo cấu hình mới.
        exec("UPDATE app_settings SET value_text='48' WHERE shop_id=? AND setting_key='complaint_window_hours'", f.shop);
        var updatedDelivered = orderComplaintInfo(f.order, CUSTOMER);
        assertEquals(48, ((Number) updatedDelivered.get("so_gio")).intValue());
        assertEquals(Instant.parse(deliveredAt).plus(java.time.Duration.ofHours(48)), Instant.parse(updatedDelivered.get("han_khieu_nai").toString()));
        var updatedPending = orderComplaintInfo(pending.order, CUSTOMER);
        assertEquals(48, ((Number) updatedPending.get("so_gio")).intValue());
        assertTrue(updatedPending.get("ly_do").toString().contains("48 giờ"));

        // Khách khác không xem được chi tiết đơn hay thông tin khiếu nại của đơn này.
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> orders.detailForCustomer(f.order, DRIVER)).status());
        long driverId = n("SELECT id FROM users WHERE email=?", DRIVER);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> claims.thongTinChoDon(f.order, driverId)).status());
    }

    @Test
    void boundaryExpiryMissingDeliveredCancelledBlockedItemsAndExistingComplaintsWorkEndToEnd() throws Exception {
        // Điều kiện biên SQL giống hệt KhieuNaiRepository: NOW(3) <= han_khieu_nai còn hạn, quá 1ms là hết hạn.
        assertEquals(1L, n("SELECT (CAST('2026-12-17 06:10:21.000' AS DATETIME(3)) <= TIMESTAMPADD(HOUR, 24, CAST('2026-12-16 06:10:21.000' AS DATETIME(3))))"));
        assertEquals(0L, n("SELECT (DATE_ADD(CAST('2026-12-17 06:10:21.000' AS DATETIME(3)), INTERVAL 1000 MICROSECOND) <= TIMESTAMPADD(HOUR, 24, CAST('2026-12-16 06:10:21.000' AS DATETIME(3))))"));

        // Đơn đã giao còn 1 dòng hàng -> gửi khiếu nại -> chi tiết đơn báo đã có khiếu nại và chặn gửi thêm.
        var f = fixture(true);
        long claimId = claims.create(form(f, "missing", List.of()), CUSTOMER);
        claims.process(claimId, "tiep-nhan", null, OWNER);
        claims.process(claimId, "yeu-cau-bo-sung", "Bổ sung ảnh gói hàng.", OWNER);
        var blockedInfo = orderComplaintInfo(f.order, CUSTOMER);
        assertEquals("DA_CO_KHIEU_NAI", blockedInfo.get("trang_thai_thoi_han"));
        assertEquals(false, blockedInfo.get("du_dieu_kien"));
        assertEquals(true, blockedInfo.get("trong_thoi_han"));
        @SuppressWarnings("unchecked")
        var sentList = (List<Map<String,Object>>) blockedInfo.get("da_gui");
        assertEquals(1, sentList.size());
        assertEquals(claimId, ((Number) sentList.get(0).get("id")).longValue());
        assertEquals("awaiting_customer", sentList.get(0).get("trang_thai"));

        // Khi cửa sổ gửi khiếu nại mới đã đóng, đơn chuyển sang HET_HAN nhưng khiếu nại đã gửi đúng hạn vẫn xử lý tiếp được.
        Thread.sleep(20);
        exec("UPDATE app_settings SET value_text='0' WHERE shop_id=? AND setting_key='complaint_window_hours'", f.shop);
        var expiredInfo = orderComplaintInfo(f.order, CUSTOMER);
        assertEquals("HET_HAN", expiredInfo.get("trang_thai_thoi_han"));
        assertEquals(false, expiredInfo.get("du_dieu_kien"));
        assertEquals(false, expiredInfo.get("trong_thoi_han"));
        assertEquals(1, ((List<?>) expiredInfo.get("da_gui")).size());
        claims.supplement(claimId, new BoSungKhieuNaiRequest("Bổ sung đúng hạn cũ", List.of()), CUSTOMER);
        assertEquals("reviewing", info(claimId).get("trang_thai"));

        // Backend vẫn chặn gửi khiếu nại mới quá hạn dù client giữ nút.
        var f2 = fixture(true);
        Thread.sleep(20);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> claims.create(form(f2, "other", List.of()), CUSTOMER)).status());

        // Đơn hủy chưa từng giao thành công: không đủ điều kiện khiếu nại sau nhận hàng.
        String keyCancel = UUID.randomUUID().toString().replace("-", "");
        long customerId = n("SELECT id FROM users WHERE email=?", CUSTOMER);
        long cancelledId = insert("""
            INSERT INTO orders(shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,
                delivery_date,ship_fee_snapshot,status_code,payment_method_code,payment_status_code,idempotency_key)
            SELECT ?,?,?, 'Khách Test','0900000099','Địa chỉ Test',id,CURRENT_DATE,0,'cancelled','cod','unpaid',?
            FROM delivery_zones WHERE shop_id=? ORDER BY id LIMIT 1
            """, f.shop, "TEST-CAN-" + keyCancel.substring(0, 12), customerId, keyCancel, f.shop);
        var cancelledInfo = orderComplaintInfo(cancelledId, CUSTOMER);
        assertEquals("KHONG_AP_DUNG", cancelledInfo.get("trang_thai_thoi_han"));
        assertEquals(false, cancelledInfo.get("du_dieu_kien"));
        assertNull(cancelledInfo.get("han_khieu_nai"));

        // Thiếu mốc delivered trong order_status_history (ví dụ đơn completed nhưng không có lịch sử delivered): không tự suy đoán hạn từ ngày đặt/hoàn tất.
        String keyNoHist = UUID.randomUUID().toString().replace("-", "");
        long noHistId = insert("""
            INSERT INTO orders(shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,
                delivery_date,ship_fee_snapshot,status_code,payment_method_code,payment_status_code,idempotency_key)
            SELECT ?,?,?, 'Khách Test','0900000099','Địa chỉ Test',id,CURRENT_DATE,0,'completed','cod','paid',?
            FROM delivery_zones WHERE shop_id=? ORDER BY id LIMIT 1
            """, f.shop, "TEST-NH-" + keyNoHist.substring(0, 12), customerId, keyNoHist, f.shop);
        long sku = n("SELECT id FROM product_variants ORDER BY id LIMIT 1");
        long noHistItem = insert("INSERT INTO order_items(order_id,variant_id,quantity,unit_price_snapshot,net_paid_snapshot) VALUES(?,?,1,50000,50000)", noHistId, sku);
        assertEquals(0L, n("SELECT COUNT(*) FROM order_status_history WHERE order_id=? AND to_code='delivered'", noHistId));
        var missingHistInfo = orderComplaintInfo(noHistId, CUSTOMER);
        assertEquals("CHUA_XAC_DINH", missingHistInfo.get("trang_thai_thoi_han"));
        assertEquals(false, missingHistInfo.get("du_dieu_kien"));
        assertNull(missingHistInfo.get("giao_thanh_cong_luc"));
        assertNull(missingHistInfo.get("han_khieu_nai"));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> claims.create(form(new Fixture(noHistId, noHistItem, f.shop), "other", List.of()), CUSTOMER)).status());
    }
}

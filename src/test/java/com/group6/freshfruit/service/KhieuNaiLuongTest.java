package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.*;
import com.group6.freshfruit.repository.DeliveryRepository;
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

@SpringBootTest
@Tag("db")
@Transactional
class KhieuNaiLuongTest {
    @Autowired JdbcClient db;
    @Autowired KhieuNaiService claims;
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
}

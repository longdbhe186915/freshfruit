package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.AddSupplierRequest;
import com.group6.freshfruit.dto.AddressRequest;
import com.group6.freshfruit.dto.CartItemRequest;
import com.group6.freshfruit.dto.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.LineCheckRequest;
import com.group6.freshfruit.dto.OrderPreviewRequest;
import com.group6.freshfruit.dto.PlaceOrderRequest;
import com.group6.freshfruit.dto.ProductRequest;
import com.group6.freshfruit.dto.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.PurchaseReceiptRequest;
import com.group6.freshfruit.dto.StockOutRequest;
import com.group6.freshfruit.dto.StockSlipRequest;
import com.group6.freshfruit.util.DocumentCode;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.transaction.AfterTransaction;

/** Luồng khách: giỏ → đặt đơn → giữ tồn → duyệt hoặc hủy → nhả tồn, chạy trên DB thật và tự hoàn tác. */
@Transactional
@Tag("db")
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
// Chuỗi bí mật VNPay chỉ dùng trong test để ký giả lời IPN; không phải khóa thật.
@SpringBootTest(properties = "freshfruit.vnpay.hash-secret=" + DonHangLuongTest.VNPAY_BI_MAT_TEST)
class DonHangLuongTest {

    static final String VNPAY_BI_MAT_TEST = "bi-mat-chi-de-test";

    @Autowired PhieuMuaService receipts;
    @Autowired KhoService kho;
    @Autowired NhaCungCapService suppliers;
    @Autowired DanhMucService categories;
    @Autowired SanPhamService products;
    @Autowired BienTheService variants;
    @Autowired GioHangService cart;
    @Autowired DiaChiService addresses;
    @Autowired DonHangService orders;
    @Autowired XuatKhoService export;
    @Autowired GiaoHangService delivery;
    @Autowired JdbcClient jdbc;
    @Autowired jakarta.persistence.EntityManager em;
    // Mọi service đọc giờ qua bean Clock; datGio() đổi giờ giữa các bước của luồng online.
    @MockitoBean Clock clock;
    @Autowired ThanhToanService payments;
    @Autowired DiemThuongService points;
    @Autowired HuyDonQuaHanJob job;
    @Autowired com.group6.freshfruit.repository.DonHangRepository orderRepo;
    @org.springframework.beans.factory.annotation.Value("${freshfruit.thanh-toan.han-phut:5}") int hanThanhToanPhut;
=======
@SpringBootTest
class OrderFlowTest {

    @Autowired PurchaseReceiptService receipts;
    @Autowired InventoryService kho;
    @Autowired SupplierService suppliers;
    @Autowired CategoryService categories;
    @Autowired ProductService products;
    @Autowired ProductVariantService variants;
    @Autowired CartService cart;
    @Autowired AddressService addresses;
    @Autowired OrderService orders;
    @Autowired StockOutService export;
    @Autowired DeliveryService delivery;
    @Autowired JdbcClient jdbc;
    @Autowired jakarta.persistence.EntityManager em;
    // Mock không làm gì = luôn mở cửa, để test không phụ thuộc giờ chạy.
    @MockitoBean StoreHoursService gioMoCua;
    // Mọi service đọc giờ qua bean Clock; datGio() đổi giờ giữa các bước của luồng online.
    @MockitoBean Clock clock;
    @Autowired PaymentService payments;
    @Autowired RewardPointService points;
    @Autowired OverdueOrderCancelJob job;
    @Autowired com.group6.freshfruit.repository.OrderRepository orderRepo;
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
    private Long testZoneId;

    @AfterTransaction
    void vungThuDuocHoanTac() {
        if (testZoneId != null) {
            assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM delivery_zones WHERE id = ?")
                    .param(testZoneId).query(Long.class).single());
        }
    }

    @BeforeEach
    void gioThat() {
        datGio(Instant.now());
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
=======
        when(gioMoCua.doc()).thenReturn(StoreHours.MAC_DINH); // giờ đóng cửa cho mốc "giao trong ngày"
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
    }

    private void datGio(Instant t) {
        Clock fixed = Clock.fixed(t, TimeUtil.VN);
        when(clock.instant()).thenReturn(fixed.instant());
        when(clock.getZone()).thenReturn(fixed.getZone());
        doAnswer(i -> fixed.withZone(i.getArgument(0))).when(clock).withZone(any()); // doAnswer: không gọi stub cũ khi đặt lại
    }

    @Test
    void cartOrderApproveAndCancel() {
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // Hàng bán: 1 sản phẩm, SKU 1 kg giá 50.000, nhập 10 kg, không đóng gói sẵn (gói được đóng khi đặt đơn).
        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new ProductRequest("SP " + suffix, "", category, plant, List.of()));
        Long sku = variants.create(product, BigDecimal.ONE, "kg", null, null);
        variants.setPrice(sku, new BigDecimal("50000"), owner);
        variants.setSelling(sku, true);
        products.setSelling(product, true);
        em.flush(); // JPA ghi giá và trạng thái trước khi SQL thuần đọc
        var today = DocumentCode.homNay();
        Long receipt = receipts.create(new PurchaseReceiptRequest(supplier,
                List.of(new PurchaseReceiptLineRequest(product, new BigDecimal("10"), new BigDecimal("20000"), today.minusDays(1), today.plusDays(9)))), staff);
        long lineId = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("id")).longValue();
        receipts.check(lineId, new LineCheckRequest(new BigDecimal("10"), BigDecimal.ZERO, null), staff);
        long lot = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("lo_id")).longValue();

        // Vùng/khung giờ thuộc transaction của test, không phụ thuộc seed trên DB chung.
        long shop = jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(owner).query(Long.class).single();
        var zoneKey = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO delivery_zones
                    (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days)
                VALUES (?, ?, 25000, 500000, 1, 1)
                """).params(shop, "Hà Nội test " + suffix).update(zoneKey);
        long zone = zoneKey.getKey().longValue();
        testZoneId = zone;
        jdbc.sql("""
                INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders)
                VALUES (?, '07:00:01', '07:00:02', 1000)
                ON DUPLICATE KEY UPDATE max_orders = 1000, is_active = 1
                """).param(shop).update();
        Long slot = jdbc.sql("""
                SELECT id FROM delivery_slots
                WHERE shop_id = ? AND start_time = '07:00:01' AND end_time = '07:00:02'
                """).param(shop).query(Long.class).single();
        var options = addresses.deliveryOptions();
        var testZone = ((List<Map<String, Object>>) options.get("vung")).stream()
                .filter(z -> ((Number) z.get("id")).longValue() == zone).findFirst().orElseThrow();
        assertEquals(1, ((Number) testZone.get("dung_khung_gio")).intValue());
        assertTrue(((List<Map<String, Object>>) options.get("khung_gio")).stream()
                .anyMatch(s -> ((Number) s.get("id")).longValue() == slot));
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        long addr = addresses.create(new DiaChiRequest("Người nhận", "0912345678", "1 Phố Thử", zone), customer);
=======
        long addr = addresses.create(new AddressRequest("Người nhận", "0912345678", "1 Phố Thử", zone), customer);
        var date = today.plusDays(1);
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java

        assertThrows(ApiException.class, () -> cart.add(new CartItemRequest(sku, 11), customer, null), "vượt 10 kg của lô");
        cart.add(new CartItemRequest(sku, 2), customer, null);
        cart.add(new CartItemRequest(sku, 1), customer, null);
        assertEquals(3, ((Number) dongGio(customer).get(0).get("so_luong")).intValue());

<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        long order = orders.place(new DatHangRequest(addr, "cod", "k-" + suffix), customer);
        assertEquals(order, orders.place(new DatHangRequest(addr, "cod", "k-" + suffix), customer), "cùng khóa thì cùng đơn");
=======
        long order = orders.place(new PlaceOrderRequest(addr, date, "cod", "k-" + suffix), customer);
        assertEquals(order, orders.place(new PlaceOrderRequest(addr, date, "cod", "k-" + suffix), customer), "cùng khóa thì cùng đơn");
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        assertEquals("pending_confirm", orders.detail(order).get("trang_thai"));
        assertEquals(0, new BigDecimal("150000").compareTo(jdbc.sql(
                "SELECT SUM(net_paid_snapshot) FROM order_items WHERE order_id = ?")
                .param(order).query(BigDecimal.class).single()));
        assertEquals(0, dongGio(customer).size(), "giỏ được xóa sau khi đặt");
        // Đặt 3 gói 1 kg: hệ thống tự đóng đúng 3 gói và giữ cả 3; kg thô còn 7.
        assertEquals(3L, jdbc.sql("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single());
        assertEquals(3L, jdbc.sql("SELECT reserved FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single());
        assertEquals(0, new BigDecimal("7").compareTo(jdbc.sql("SELECT fn_lot_raw_kg(?)").param(lot).query(BigDecimal.class).single()), "10 kg - 3 kg đã đóng");

        // Hủy: phần giữ được nhả; 3 gói đã đóng ngầm vẫn nằm ở SKU này, kg thô không trả lại.
        orders.cancel(order, "đổi ý", customer);
        assertEquals("cancelled", orders.detail(order).get("trang_thai"));
        assertEquals(3L, jdbc.sql("SELECT available FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single());

        // SKU 5 kg cùng sản phẩm: mua 1 gói thì trừ đúng 5 kg khỏi lô (mua 1 gói 1 kg trừ 1 kg như trên).
        Long sku5 = variants.create(product, new BigDecimal("5"), "kg", null, null);
        variants.setPrice(sku5, new BigDecimal("240000"), owner);
        variants.setSelling(sku5, true);
        em.flush();
        cart.add(new CartItemRequest(sku5, 1), customer, null);
        long big = orders.place(new PlaceOrderRequest(addr, date, "cod", "k5-" + suffix), customer);
        assertEquals(0, new BigDecimal("2").compareTo(jdbc.sql("SELECT fn_lot_raw_kg(?)").param(lot).query(BigDecimal.class).single()), "7 kg - 5 kg của gói 5 kg");
        assertEquals(1L, jdbc.sql("SELECT reserved FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku5).query(Long.class).single());
        assertThrows(ApiException.class, () -> cart.add(new CartItemRequest(sku5, 1), customer, null), "còn 2 kg thô, không đủ thêm gói 5 kg");
        orders.cancel(big, "thử", customer);
        assertThrows(ApiException.class, () -> orders.approve(order, owner), "đơn đã hủy không duyệt được");

        // Duyệt đơn mới.
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        cart.add(new DongGioHangRequest(sku, 2), customer, null);
        long second = orders.place(new DatHangRequest(addr, "cod", "k2-" + suffix), customer);
=======
        cart.add(new CartItemRequest(sku, 2), customer, null);
        long second = orders.place(new PlaceOrderRequest(addr, date, "cod", "k2-" + suffix), customer);
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        orders.approve(second, owner);
        assertEquals("confirmed", orders.detail(second).get("trang_thai"));
        assertThrows(ApiException.class, () -> orders.cancel(second, null, customer), "đã duyệt thì khách không hủy");

        // Xuất kho không cần QR; server dùng hàng đã giữ theo đơn.
        assertEquals(1, export.queue().stream().filter(q -> ((Number) q.get("don_id")).longValue() == second).count());
        long shipment = export.export(second, new StockOutRequest(), staff);
        assertThrows(ApiException.class, () -> export.export(second, new StockOutRequest(), staff), "không xuất trùng");
        assertEquals("shipped_out", orders.detail(second).get("trang_thai"));
        assertEquals(1L, jdbc.sql("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single(), "3 gói đã đóng, xuất 2, còn 1");

        assertEquals(0, orders.salesOfProduct(product).size(), "chưa giao thì chưa tính là đơn mua thành công");

        // Giao hàng: chưa phân công thì không bắt đầu được; thất bại rồi giao lại; thành công cần ảnh.
        String driver = jdbc.sql("SELECT email FROM users WHERE phone = '0900000004'").query(String.class).single();
        long driverId = jdbc.sql("SELECT id FROM users WHERE phone = '0900000004'").query(Long.class).single();
        assertThrows(ApiException.class, () -> delivery.start(shipment, driver));
        delivery.assign(shipment, driverId);
        assertThrows(ApiException.class, () -> delivery.start(shipment, driver), "chưa bàn giao không bắt đầu được");
        delivery.handOver(shipment, driverId, java.time.Instant.parse(jdbc.sql(
                "SELECT DATE_FORMAT(assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id=?")
                .param(shipment).query(String.class).single()));
        delivery.start(shipment, driver);
        assertEquals(driverId, jdbc.sql("SELECT delivery_staff_id FROM delivery_attempts WHERE shipment_id = ? AND ended_at IS NULL")
                .param(shipment).query(Long.class).single());
        assertEquals("delivering", orders.detail(second).get("trang_thai"));
        delivery.finish(shipment, new CompleteDeliveryRequest("failed", "customer_absent", null, "không có nhà", null), driver);
        delivery.reschedule(shipment, new com.group6.freshfruit.dto.RescheduleDeliveryRequest(java.time.Instant.now().plusSeconds(3600), "Khách hẹn lại", 1L), "staff@freshfruit.test");
        jdbc.sql("UPDATE shipments SET rescheduled_at=TIMESTAMPADD(SECOND,-1,NOW(3)) WHERE id=?").param(shipment).update();
        delivery.start(shipment, driver);
        var codTotal = (java.math.BigDecimal) ((java.util.Map<?, ?>) delivery.detailForStaff(shipment, driver)
                .get("van_don")).get("tong_tien");
        assertThrows(RuntimeException.class, () -> delivery.finish(shipment,
                new CompleteDeliveryRequest("success", null, List.of(), null, codTotal), driver), "giao thành công cần ảnh");
        delivery.finish(shipment, new CompleteDeliveryRequest("success", null, List.of("/uploads/x.jpg"), null, codTotal), driver);
        assertEquals("delivered", orders.detail(second).get("trang_thai"));
        assertEquals("paid", orders.detail(second).get("thanh_toan"), "COD thu tiền khi giao");
        orders.confirmReceived(second, customer);
        assertEquals("completed", orders.detail(second).get("trang_thai"));
        var sales = orders.salesOfProduct(product);
        assertEquals(1, sales.size(), "chỉ đơn đã giao/hoàn tất, không tính đơn đã hủy");
        assertEquals(2, ((Number) sales.get(0).get("so_luong")).intValue());
        assertEquals("completed", sales.get(0).get("trang_thai"));
        assertEquals(0, new BigDecimal("100000").compareTo((BigDecimal) sales.get(0).get("thuc_tra")));
    }

    @Test
    void onlineThanhToanVaHuyQuaHan() {
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        long customerId = jdbc.sql("SELECT id FROM users WHERE phone = '0900000005'").query(Long.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // Hàng bán riêng: SKU 1 kg giá 50.000, 5 gói.
        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new ProductRequest("SP " + suffix, "", category, plant, List.of()));
        Long sku = variants.create(product, BigDecimal.ONE, "kg", null, null);
        variants.setPrice(sku, new BigDecimal("50000"), owner);
        variants.setSelling(sku, true);
        products.setSelling(product, true);
        em.flush();
        var today = DocumentCode.homNay();
        Long receipt = receipts.create(new PurchaseReceiptRequest(supplier,
                List.of(new PurchaseReceiptLineRequest(product, new BigDecimal("10"), new BigDecimal("20000"), today.minusDays(1), today.plusDays(9)))), staff);
        long lineId = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("id")).longValue();
        receipts.check(lineId, new LineCheckRequest(new BigDecimal("10"), BigDecimal.ZERO, null), staff);
        long lot = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("lo_id")).longValue();

        long shop = jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(owner).query(Long.class).single();
        var zoneKey = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO delivery_zones (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days)
                VALUES (?, ?, 25000, 500000, 0, 1)
                """).params(shop, "Online test " + suffix).update(zoneKey);
        testZoneId = zoneKey.getKey().longValue();
        long addr = addresses.create(new AddressRequest("Người nhận", "0912345678", "1 Phố Thử", testZoneId), customer);
        String conBan = "SELECT available FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?";

        // Giờ đặt ở năm 2000: hạn của đơn thử sớm hơn mọi đơn thật trên DB chung, nên job chỉ hủy đơn thử.
        Instant t0 = Instant.parse("2000-01-01T00:00:00Z");
        datGio(t0);
        int hold = hanThanhToanPhut;
        Instant han = t0.plusSeconds(hold * 60L);
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
=======
        // Ngày giao tính theo Clock (chỉ chọn được tới +7 ngày); thêm một khung giờ để ngày đó có sức chứa.
        var date = LocalDate.ofInstant(t0, TimeUtil.VN).plusDays(1);
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        jdbc.sql("""
                INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders)
                VALUES (?, '07:00:01', '07:00:02', 1000)
                ON DUPLICATE KEY UPDATE max_orders = 1000, is_active = 1
                """).param(shop).update();

<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        // 1. Đặt online: chờ thanh toán, hạn = giờ Clock + freshfruit.thanh-toan.han-phut, giữ kho, xóa giỏ; tạo link -> giao dịch created.
        cart.add(new DongGioHangRequest(sku, 2), customer, null);
        long paid = orders.place(new DatHangRequest(addr, "online", "o1-" + suffix), customer);
=======
        // 1. Đặt online: chờ thanh toán, hạn = giờ Clock + order_hold_minutes, giữ kho, xóa giỏ; tạo link -> giao dịch created.
        cart.add(new CartItemRequest(sku, 2), customer, null);
        long paid = orders.place(new PlaceOrderRequest(addr, date, "online", "o1-" + suffix), customer);
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        long ownerId = jdbc.sql("SELECT id FROM users WHERE phone = '0900000002'").query(Long.class).single();
        String baoShop = "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND JSON_EXTRACT(payload, '$.order_id') = ?";
        assertEquals(0L, jdbc.sql(baoShop).params(ownerId, paid).query(Long.class).single(), "chưa trả thì shop chưa được báo");
        assertEquals("pending_payment", orders.detail(paid).get("trang_thai"));
        // Danh sách "Đơn của tôi" đọc từ DB thật (cả khi gom đơn guest theo SĐT): hạn là chuỗi ISO UTC.
        for (boolean gom : new boolean[] {false, true}) {
            var mine = orders.lichSuMua(customer, gom).stream().filter(r -> ((Number) r.get("id")).longValue() == paid).findFirst().orElseThrow();
            assertEquals(han.toString(), mine.get("han_thanh_toan"));
        }
        assertEquals(LocalDateTime.ofInstant(han, ZoneOffset.UTC), jdbc.sql("SELECT payment_due_at FROM orders WHERE id = ?")
                .param(paid).query(LocalDateTime.class).single());
        assertEquals(0L, jdbc.sql(conBan).params(lot, sku).query(Long.class).single(), "gói chỉ được đóng khi đặt đơn: đóng 2, giữ cả 2");
        assertEquals(0, dongGio(customer).size(), "giỏ được xóa sau khi đặt");
        String ma = payments.taoLink(paid, customer).get("ma_giao_dich");
        assertEquals("created", jdbc.sql("SELECT status_code FROM payment_transactions WHERE gateway_txn_ref = ?")
                .param(ma).query(String.class).single());

<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        // 2. VNPay báo thành công (IPN có chữ ký đúng): chờ xác nhận và đã trả.
        String soTien = CongVnpay.soTienGui(jdbc.sql("SELECT amount FROM payment_transactions WHERE gateway_txn_ref = ?")
                .param(ma).query(java.math.BigDecimal.class).single());
        var bao = new java.util.TreeMap<String, String>(java.util.Map.of("vnp_TxnRef", CongVnpay.txnRef(ma),
                "vnp_Amount", soTien, "vnp_ResponseCode", "00", "vnp_TransactionStatus", "00"));
        bao.put("vnp_SecureHash", CongVnpay.ky(bao, VNPAY_BI_MAT_TEST));
        assertEquals("00", payments.vnpayBaoKetQua(bao).rspCode());
=======
        // 2. Thanh toán giả lập thành công: chờ xác nhận và đã trả.
        assertEquals(PaymentResult.HanhDong.XAC_NHAN_DON, payments.giaLap(ma, "thanh_cong", customer));
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        assertEquals("pending_confirm", orders.detail(paid).get("trang_thai"));
        assertEquals("paid", orders.detail(paid).get("thanh_toan"));
        assertTrue(jdbc.sql(baoShop).params(ownerId, paid).query(Long.class).single() > 0, "trả xong thì shop được báo đơn mới");

        // Đơn online thứ hai, dùng điểm nếu cấu hình cho phép.
        points.dieuChinhDiem(customerId, 1);
        int diem = Math.min(1, points.tranDiemToiDa(new BigDecimal("50000")));
        assertTrue(diem > 0, "cấu hình điểm phải cho dùng điểm");
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        cart.add(new DongGioHangRequest(sku, 1), customer, null);
        long overdue = orders.place(new DatHangRequest(addr, "online", "o2-" + suffix, null, diem), customer);
        assertEquals(2L, jdbc.sql(conBan).params(lot, sku).query(Long.class).single());
=======
        cart.add(new CartItemRequest(sku, 1), customer, null);
        long overdue = orders.place(new PlaceOrderRequest(addr, date, "online", "o2-" + suffix, null, diem), customer);
        assertEquals(0L, jdbc.sql(conBan).params(lot, sku).query(Long.class).single());
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java

        // 4. Đúng mốc hạn: chưa quá hạn, job không hủy.
        datGio(han);
        job.chay();
        assertEquals("pending_payment", orders.detail(overdue).get("trang_thai"));

        // 3. Quá hạn 1 giây: job hủy, nhả kho (người tạo phiếu là khách), hoàn điểm đã dùng.
        datGio(han.plusSeconds(1));
        job.chay();
        assertEquals("cancelled", orders.detail(overdue).get("trang_thai"));
        assertEquals("pending_confirm", orders.detail(paid).get("trang_thai"), "đơn đã trả không bị hủy");
        assertEquals(1L, jdbc.sql(conBan).params(lot, sku).query(Long.class).single(), "nhả 1 gói của đơn quá hạn: đã đóng 3, còn giữ 2");
        assertEquals(customerId, jdbc.sql("SELECT created_by FROM stock_documents WHERE order_id = ? AND doc_type_code = 'release'")
                .param(overdue).query(Long.class).single());
        assertEquals(diem, jdbc.sql("""
                SELECT COALESCE(SUM(points), 0) FROM loyalty_transactions
                WHERE order_id = ? AND txn_type_code = 'refund_on_cancel'""").param(overdue).query(Integer.class).single());
    }

    /**
     * Phí ship (SPEC 2.8): slot_id = NULL, phí lẻ/lô lưu vào ship_fee_snapshot.
     * Khách không chọn ngày giao; delivery_date của đơn là ngày đặt theo giờ VN.
     */
    @Test
    @SuppressWarnings("unchecked")
    void datPhiShipLeVaLo() {
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // SKU 1 kg giá 20.000, 15 gói.
        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new ProductRequest("SP " + suffix, "", category, plant, List.of()));
        Long sku = variants.create(product, BigDecimal.ONE, "kg", null, null);
        variants.setPrice(sku, new BigDecimal("20000"), owner);
        variants.setSelling(sku, true);
        products.setSelling(product, true);
        em.flush();
        var today = DocumentCode.homNay();
        Long receipt = receipts.create(new PurchaseReceiptRequest(supplier,
                List.of(new PurchaseReceiptLineRequest(product, new BigDecimal("20"), new BigDecimal("10000"), today.minusDays(1), today.plusDays(9)))), staff);
        long lineId = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("id")).longValue();
        receipts.check(lineId, new LineCheckRequest(new BigDecimal("20"), BigDecimal.ZERO, null), staff);
        long lot = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("lo_id")).longValue();

        // Vùng phí 25.000, miễn phí từ 500.000 (hoàn tác sau test).
        long shop = jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(owner).query(Long.class).single();
        var zoneKey = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO delivery_zones (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days)
                VALUES (?, ?, 25000, 500000, 0, 1)
                """).params(shop, "Phí ship test " + suffix).update(zoneKey);
        testZoneId = zoneKey.getKey().longValue();
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        long addr = addresses.create(new DiaChiRequest("Người nhận", "0912345678", "1 Phố Thử", testZoneId), customer);
        String phi = "SELECT ship_fee_snapshot FROM orders WHERE id = ? AND slot_id IS NULL";

        // Đơn lẻ 3 kg: chỉ phí vùng.
        cart.add(new DongGioHangRequest(sku, 3), customer, null);
        var le = orders.tinhTam(new TinhTamRequest(addr, null, 0), customer);
        assertEquals(PhiShip.LE, le.loaiDon());
=======
        long addr = addresses.create(new AddressRequest("Người nhận", "0912345678", "1 Phố Thử", testZoneId), customer);
        var date = today.plusDays(7);
        long daCo = jdbc.sql("""
                SELECT COUNT(*) FROM orders
                WHERE shop_id = ? AND delivery_date = ? AND status_code NOT IN ('cancelled', 'rejected')""")
                .params(shop, date).query(Long.class).single();
        jdbc.sql("UPDATE delivery_slots SET is_active = 0 WHERE shop_id = ?").param(shop).update();
        assertEquals(jdbc.sql("SELECT fn_setting_int(?, 'max_orders_per_slot')").param(shop).query(Integer.class).single(),
                orderRepo.sucChuaNgay(shop, true), "tắt hết khung giờ: sức chứa ngày = max_orders_per_slot");
        jdbc.sql("""
                INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders)
                VALUES (?, '07:00:01', '07:00:02', ?)
                ON DUPLICATE KEY UPDATE max_orders = VALUES(max_orders), is_active = 1
                """).params(shop, daCo + 2).update();
        java.util.function.Function<LocalDate, Map<String, Object>> ngay = d -> orders.ngayGiao(addr, customer).stream()
                .filter(r -> d.equals(r.get("ngay"))).findFirst().orElseThrow();
        assertEquals(Boolean.TRUE, ngay.apply(date).get("chon_duoc"));
        assertEquals(DeliveryDate.CHUA_DU_NGAY_CHUAN_BI, ngay.apply(today).get("ly_do"), "vùng cần 1 ngày chuẩn bị");
        String phi = "SELECT ship_fee_snapshot FROM orders WHERE id = ? AND slot_id IS NULL";

        // Đơn lẻ 3 kg: chỉ phí vùng.
        cart.add(new CartItemRequest(sku, 3), customer, null);
        var le = orders.tinhTam(new OrderPreviewRequest(addr, date, null, 0), customer);
        assertEquals(ShippingFee.LE, le.loaiDon());
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        assertEquals(0, new BigDecimal("440000").compareTo(le.conThieuDeMienPhi()));
        // Vùng không đặt ngưỡng miễn phí: dùng app_settings.free_ship_threshold của shop.
        var zone2 = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO delivery_zones (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days)
                VALUES (?, ?, 25000, NULL, 0, 1)
                """).params(shop, "Không ngưỡng test " + suffix).update(zone2);
        long addr2 = addresses.create(new AddressRequest("Người nhận", "0912345678", "2 Phố Thử", zone2.getKey().longValue()), customer);
        Integer nguongShop = jdbc.sql("SELECT fn_setting_int(?, 'free_ship_threshold')").param(shop).query(Integer.class).single();
        assertTrue(nguongShop != null && nguongShop > 60000, "app_settings cần free_ship_threshold > 60.000 cho test này");
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        var macDinh = orders.tinhTam(new TinhTamRequest(addr2, null, 0), customer);
        assertEquals(0, new BigDecimal("25000").compareTo(macDinh.phiCoBan()));
        assertEquals(0, BigDecimal.valueOf(nguongShop - 60000L).compareTo(macDinh.conThieuDeMienPhi()));
        long donLe = orders.place(new DatHangRequest(addr, "cod", "n1-" + suffix), customer);
=======
        var macDinh = orders.tinhTam(new OrderPreviewRequest(addr2, date, null, 0), customer);
        assertEquals(0, new BigDecimal("25000").compareTo(macDinh.phiCoBan()));
        assertEquals(0, BigDecimal.valueOf(nguongShop - 60000L).compareTo(macDinh.conThieuDeMienPhi()));
        long donLe = orders.place(new PlaceOrderRequest(addr, date, "cod", "n1-" + suffix), customer);
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
        assertEquals(0, new BigDecimal("25000").compareTo(jdbc.sql(phi).param(donLe).query(BigDecimal.class).single()));
        assertEquals(LocalDate.now(clock.withZone(ThoiGian.VN)), jdbc.sql("SELECT delivery_date FROM orders WHERE id = ?")
                .param(donLe).query(LocalDate.class).single(), "delivery_date = ngày đặt");

        // Đơn lô 10 kg: phí vùng + phụ phí lô 20.000.
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/DonHangLuongTest.java
        cart.add(new DongGioHangRequest(sku, 10), customer, null);
        var lo = orders.tinhTam(new TinhTamRequest(addr, null, 0), customer);
        assertEquals(PhiShip.LO, lo.loaiDon());
        assertEquals(0, new BigDecimal("45000").compareTo(lo.phiShip()));
        long donLo = orders.place(new DatHangRequest(addr, "cod", "n2-" + suffix), customer);
        assertEquals(0, new BigDecimal("45000").compareTo(jdbc.sql(phi).param(donLo).query(BigDecimal.class).single()));

=======
        cart.add(new CartItemRequest(sku, 10), customer, null);
        var lo = orders.tinhTam(new OrderPreviewRequest(addr, date, null, 0), customer);
        assertEquals(ShippingFee.LO, lo.loaiDon());
        assertEquals(0, new BigDecimal("45000").compareTo(lo.phiShip()));
        long donLo = orders.place(new PlaceOrderRequest(addr, date, "cod", "n2-" + suffix), customer);
        assertEquals(0, new BigDecimal("45000").compareTo(jdbc.sql(phi).param(donLo).query(BigDecimal.class).single()));

        // Ngày đã đủ: tính tạm và đặt đều bị từ chối, danh sách ngày báo hết chỗ.
        assertEquals("het_cho", ngay.apply(date).get("ly_do"));
        cart.add(new CartItemRequest(sku, 1), customer, null);
        var full = assertThrows(ApiException.class,
                () -> orders.place(new PlaceOrderRequest(addr, date, "cod", "n3-" + suffix), customer));
        assertTrue(full.getMessage().contains("đã đủ đơn"), full.getMessage());
        assertThrows(ApiException.class, () -> orders.tinhTam(new OrderPreviewRequest(addr, date, null, 0), customer));
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/OrderFlowTest.java
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> dongGio(String email) {
        return (List<Map<String, Object>>) cart.trangThai(email, null).get("dong");
    }
}

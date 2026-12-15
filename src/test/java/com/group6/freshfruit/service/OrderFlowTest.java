package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.PlaceOrderRequest;
import com.group6.freshfruit.dto.AddressRequest;
import com.group6.freshfruit.dto.CartItemRequest;
import com.group6.freshfruit.dto.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.StockOutRequest;
import com.group6.freshfruit.dto.LineCheckRequest;
import com.group6.freshfruit.dto.PurchaseReceiptRequest;
import com.group6.freshfruit.dto.ProductRequest;
import com.group6.freshfruit.dto.AddSupplierRequest;
import com.group6.freshfruit.util.DocumentCode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.transaction.AfterTransaction;

/** Luồng khách: giỏ → đặt đơn → giữ tồn → duyệt hoặc hủy → nhả tồn, chạy trên DB thật và tự hoàn tác. */
@Transactional
@Tag("db")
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
    private Long testZoneId;

    @AfterTransaction
    void vungThuDuocHoanTac() {
        if (testZoneId != null) {
            assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM delivery_zones WHERE id = ?")
                    .param(testZoneId).query(Long.class).single());
        }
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
        long addr = addresses.create(new AddressRequest("Người nhận", "0912345678", "1 Phố Thử", zone), customer);
        var date = today.plusDays(1);

        assertThrows(ApiException.class, () -> cart.add(new CartItemRequest(sku, 11), customer), "vượt 10 kg của lô");
        cart.add(new CartItemRequest(sku, 2), customer);
        cart.add(new CartItemRequest(sku, 1), customer);
        assertEquals(3, ((Number) cart.items(customer).get(0).get("so_luong")).intValue());

        assertThrows(ApiException.class, () -> orders.place(new PlaceOrderRequest(addr, slot, date, "online", "o-" + suffix), customer), "chưa mở đơn online");
        long order = orders.place(new PlaceOrderRequest(addr, slot, date, "cod", "k-" + suffix), customer);
        assertEquals(order, orders.place(new PlaceOrderRequest(addr, slot, date, "cod", "k-" + suffix), customer), "cùng khóa thì cùng đơn");
        assertEquals("pending_confirm", orders.detail(order).get("trang_thai"));
        assertEquals(0, new BigDecimal("150000").compareTo(jdbc.sql(
                "SELECT SUM(net_paid_snapshot) FROM order_items WHERE order_id = ?")
                .param(order).query(BigDecimal.class).single()));
        assertEquals(0, cart.items(customer).size(), "giỏ được xóa sau khi đặt");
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
        cart.add(new CartItemRequest(sku5, 1), customer);
        long big = orders.place(new PlaceOrderRequest(addr, slot, date, "cod", "k5-" + suffix), customer);
        assertEquals(0, new BigDecimal("2").compareTo(jdbc.sql("SELECT fn_lot_raw_kg(?)").param(lot).query(BigDecimal.class).single()), "7 kg - 5 kg của gói 5 kg");
        assertEquals(1L, jdbc.sql("SELECT reserved FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku5).query(Long.class).single());
        assertThrows(ApiException.class, () -> cart.add(new CartItemRequest(sku5, 1), customer), "còn 2 kg thô, không đủ thêm gói 5 kg");
        orders.cancel(big, "thử", customer);
        assertThrows(ApiException.class, () -> orders.approve(order, owner), "đơn đã hủy không duyệt được");

        // Duyệt đơn mới.
        cart.add(new CartItemRequest(sku, 2), customer);
        long second = orders.place(new PlaceOrderRequest(addr, slot, date, "cod", "k2-" + suffix), customer);
        orders.approve(second, owner);
        assertEquals("confirmed", orders.detail(second).get("trang_thai"));
        assertThrows(ApiException.class, () -> orders.cancel(second, null, customer), "đã duyệt thì khách không hủy");

        // Xuất kho: quét sai QR bị chặn, quét đúng thì đơn sang đã xuất kho và có vận đơn.
        assertEquals(1, export.queue().stream().filter(q -> ((Number) q.get("don_id")).longValue() == second).count());
        String lotCode = jdbc.sql("SELECT lot_code FROM lots WHERE id = ?").param(lot).query(String.class).single();
        assertThrows(ApiException.class, () -> export.export(second, new StockOutRequest(List.of(new StockOutRequest.Quet(lot, "sai"))), staff));
        long shipment = export.export(second, new StockOutRequest(List.of(new StockOutRequest.Quet(lot, "FF-" + lotCode))), staff);
        assertEquals("shipped_out", orders.detail(second).get("trang_thai"));
        assertEquals(1L, jdbc.sql("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single(), "3 gói đã đóng, xuất 2, còn 1");

        assertEquals(0, orders.salesOfProduct(product).size(), "chưa giao thì chưa tính là đơn mua thành công");

        // Giao hàng: chưa phân công thì không bắt đầu được; thất bại rồi giao lại; thành công cần ảnh.
        String driver = jdbc.sql("SELECT email FROM users WHERE phone = '0900000004'").query(String.class).single();
        long driverId = jdbc.sql("SELECT id FROM users WHERE phone = '0900000004'").query(Long.class).single();
        assertThrows(ApiException.class, () -> delivery.start(shipment, driver));
        delivery.assign(shipment, driverId);
        delivery.start(shipment, driver);
        assertEquals(driverId, jdbc.sql("SELECT delivery_staff_id FROM delivery_attempts WHERE shipment_id = ? AND ended_at IS NULL")
                .param(shipment).query(Long.class).single());
        assertEquals("delivering", orders.detail(second).get("trang_thai"));
        delivery.finish(shipment, new CompleteDeliveryRequest("failed", "customer_absent", null, "không có nhà"), driver);
        delivery.start(shipment, driver);
        assertThrows(RuntimeException.class, () -> delivery.finish(shipment, new CompleteDeliveryRequest("success", null, List.of(), null), driver), "giao thành công cần ảnh");
        delivery.finish(shipment, new CompleteDeliveryRequest("success", null, List.of("/uploads/x.jpg"), null), driver);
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
}

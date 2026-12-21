package com.group6.freshfruit.service.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.dto.inventory.AddSupplierRequest;
import com.group6.freshfruit.dto.inventory.SupplierProductsRequest;
import com.group6.freshfruit.dto.account.AddressRequest;
import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.order.LineCheckRequest;
import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
import com.group6.freshfruit.dto.inventory.ReceiveReturnRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.dto.inventory.StockOutRequest;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.util.DocumentCode;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.account.AddressService;
import com.group6.freshfruit.service.cart.CartService;
import com.group6.freshfruit.service.catalog.CategoryService;
import com.group6.freshfruit.service.catalog.ProductService;
import com.group6.freshfruit.service.catalog.ProductVariantService;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.order.OrderService;
import com.group6.freshfruit.service.shop.StoreHours;
import com.group6.freshfruit.service.shop.StoreHoursService;

/** Kiểm tra đơn vị quy đổi giá vốn khi đóng gói, giữ, xuất, hủy và nhận hoàn trên DB thật (tự hoàn tác). */
@Tag("db")
@SpringBootTest
@Transactional
class StockCostSnapshotDbTest {

    @Autowired PurchaseReceiptService receipts;
    @Autowired SupplierService suppliers;
    @Autowired CategoryService categories;
    @Autowired ProductService products;
    @Autowired ProductVariantService variants;
    @Autowired CartService cart;
    @Autowired AddressService addresses;
    @Autowired OrderService orders;
    @Autowired OrderRepository orderRepo;
    @Autowired StockOutService stockOut;
    @Autowired DeliveryService delivery;
    @Autowired ReturnToStockService returnToStock;
    @Autowired InventoryService inventory;
    @Autowired JdbcClient jdbc;
    @Autowired EntityManager em;
    @MockitoBean StoreHoursService storeHours;

    @Test
    @SuppressWarnings("unchecked")
    void unitCostConsistentFor500gAnd1kgAcrossPackingReserveIssueDisposalAndReturn() {
        when(storeHours.doc()).thenReturn(StoreHours.MAC_DINH);
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String driver = jdbc.sql("SELECT email FROM users WHERE phone = '0900000004'").query(String.class).single();
        long driverId = jdbc.sql("SELECT id FROM users WHERE email = ?").param(driver).query(Long.class).single();
        long staffId = jdbc.sql("SELECT id FROM users WHERE email = ?").param(staff).query(Long.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var today = DocumentCode.homNay();

        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Hà Nội"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new ProductRequest("Nho " + suffix, "", category, plant, List.of()));
        Long sku500g = variants.create(product, new BigDecimal("0.5"), "kg", null, null);
        Long sku1kg = variants.create(product, BigDecimal.ONE, "kg", null, null);
        variants.setSelling(sku500g, true);
        variants.setSelling(sku1kg, true);
        variants.setPrice(sku500g, new BigDecimal("70000"), owner);
        variants.setPrice(sku1kg, new BigDecimal("130000"), owner);
        variants.setSelling(sku500g, true);
        variants.setSelling(sku1kg, true);
        products.setSelling(product, true);
        em.flush();

        // Giá nhập 80.000đ/kg -> gói 500g phải chốt 40.000đ, gói 1kg chốt 80.000đ.
        suppliers.setProducts(supplier, new SupplierProductsRequest(List.of(product)));
        Long receipt = receipts.create(new PurchaseReceiptRequest(supplier, List.of(
                new PurchaseReceiptLineRequest(product, new BigDecimal("10"), new BigDecimal("80000"), today.minusDays(1), today.plusDays(7)))), staff);
        long lineId = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("id")).longValue();
        receipts.check(lineId, new LineCheckRequest(true, null, null), staff);
        long lot = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("lo_id")).longValue();

        long shop = jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(owner).query(Long.class).single();
        var zoneKey = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO delivery_zones (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days)
                VALUES (?, ?, 20000, 500000, 0, 1)""").params(shop, "Zone " + suffix).update(zoneKey);
        long addr = addresses.create(new AddressRequest("Khách", "0912345678", "1 Phố Thử", zoneKey.getKey().longValue()), customer);
        jdbc.sql("""
                INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders)
                VALUES (?, '07:00:01', '07:00:02', 1000) ON DUPLICATE KEY UPDATE max_orders = 1000, is_active = 1""").param(shop).update();

        cart.add(new CartItemRequest(sku500g, 3), customer, null);
        cart.add(new CartItemRequest(sku1kg, 1), customer, null);
        long orderId = orders.place(new PlaceOrderRequest(addr, "cod", "cost-" + suffix), customer);
        orders.approve(orderId, owner);
        long shipmentId = stockOut.export(orderId, new StockOutRequest(), staff);

        assertEquals(0, new BigDecimal("40000.00").compareTo(snapshot(orderId, "packing", sku500g)));
        assertEquals(0, new BigDecimal("40000.00").compareTo(snapshot(orderId, "reserve", sku500g)));
        assertEquals(0, new BigDecimal("40000.00").compareTo(snapshot(orderId, "issue", sku500g)));
        assertEquals(0, new BigDecimal("80000.00").compareTo(snapshot(orderId, "packing", sku1kg)));
        assertEquals(0, new BigDecimal("80000.00").compareTo(snapshot(orderId, "reserve", sku1kg)));
        assertEquals(0, new BigDecimal("80000.00").compareTo(snapshot(orderId, "issue", sku1kg)));

        BigDecimal totalIssueCost = jdbc.sql("""
                SELECT SUM(-l.quantity_delta * l.unit_cost_snapshot)
                FROM stock_document_lines l JOIN stock_documents d ON d.id = l.document_id
                WHERE d.order_id = ? AND d.doc_type_code = 'issue'""").param(orderId).query(BigDecimal.class).single();
        assertEquals(0, new BigDecimal("200000.00").compareTo(totalIssueCost), "3 * 40k + 1 * 80k = 200k");

        // Hoàn hàng về kho: return_in giữ đúng giá vốn gốc 40.000đ/gói 500g và 80.000đ/gói 1kg.
        delivery.assign(shipmentId, driverId);
        Instant assignedAt = Instant.parse(jdbc.sql("SELECT DATE_FORMAT(assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id = ?")
                .param(shipmentId).query(String.class).single());
        delivery.handOver(shipmentId, driverId, assignedAt);
        delivery.start(shipmentId, driver);
        delivery.finish(shipmentId, new CompleteDeliveryRequest("failed", "refused", null, "Khách từ chối", null), driver);
        delivery.requestReturn(shipmentId, new ReturnToStockRequest("Hoàn kho", 1L), staff);
        returnToStock.receive(shipmentId, new ReceiveReturnRequest(List.of(
                new ReceiveReturnRequest.Dong(lot, sku500g, 3, 2),
                new ReceiveReturnRequest.Dong(lot, sku1kg, 1, 1)), "Đạt 2 gói 500g, 1 gói 1kg"), staff);

        assertEquals(0, new BigDecimal("40000.00").compareTo(snapshot(orderId, "return_in", sku500g)));
        assertEquals(0, new BigDecimal("80000.00").compareTo(snapshot(orderId, "return_in", sku1kg)));

        // Hủy hàng 500g trong kho cũng ghi đúng 40.000đ/gói.
        var disposal = inventory.create(new StockSlipRequest("huy", lot, sku500g, 1, null, null, "Hỏng khi nhận hoàn"), staff);
        BigDecimal disposalUnitCost = jdbc.sql("SELECT unit_cost_snapshot FROM stock_document_lines WHERE document_id = ?")
                .param(disposal.get("id")).query(BigDecimal.class).single();
        assertEquals(0, new BigDecimal("40000.00").compareTo(disposalUnitCost));

        // Lô chưa có giá nhập: không được âm thầm ghi 0 vào insertDocLine.
        var nullCostLot = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO lots (shop_id, lot_code, source_code, purchase_line_id, product_id, harvested_on, expires_on, accepted_kg, unit_cost_per_kg, status_code, qr_code)
                VALUES (?, ?, 'harvested', NULL, ?, CURRENT_DATE, DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY), 5, NULL, 'passed', ?)""")
                .params(shop, "LOT-NULL-" + suffix, product, "FF-NULL-" + suffix).update(nullCostLot);
        long fakePackDoc = orderRepo.insertDoc(shop, DocumentCode.tao("PK"), "packing", null, staffId);
        var packEx = assertThrows(org.springframework.dao.DataAccessException.class,
                () -> orderRepo.insertPackLine(fakePackDoc, nullCostLot.getKey().longValue(), sku500g, 1));
        assertTrue(packEx.getMessage().contains("LOT_NO_COST"));
        long fakeDoc = orderRepo.insertDoc(shop, DocumentCode.tao("PK"), "reserve", orderId, staffId);
        assertThrows(org.springframework.dao.DataAccessException.class,
                () -> orderRepo.insertDocLine(fakeDoc, nullCostLot.getKey().longValue(), sku500g, 1, orderId));
    }

    private BigDecimal snapshot(long orderId, String docType, long variantId) {
        if ("packing".equals(docType)) {
            return jdbc.sql("""
                    SELECT l.unit_cost_snapshot FROM stock_document_lines l
                    JOIN stock_documents d ON d.id = l.document_id
                    WHERE d.doc_type_code = 'packing' AND l.variant_id = ?
                    ORDER BY l.id DESC LIMIT 1""").param(variantId).query(BigDecimal.class).single();
        }
        return jdbc.sql("""
                SELECT l.unit_cost_snapshot FROM stock_document_lines l
                JOIN stock_documents d ON d.id = l.document_id
                WHERE d.order_id = ? AND d.doc_type_code = ? AND l.variant_id = ?
                ORDER BY l.id DESC LIMIT 1""").params(orderId, docType, variantId).query(BigDecimal.class).single();
    }
}

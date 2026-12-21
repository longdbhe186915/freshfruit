package com.group6.freshfruit.service.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.dto.inventory.AddSupplierRequest;
import com.group6.freshfruit.dto.inventory.SupplierProductsRequest;
import com.group6.freshfruit.dto.account.AddressRequest;
import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.dto.order.LineCheckRequest;
import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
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
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.account.AddressService;
import com.group6.freshfruit.service.cart.CartService;
import com.group6.freshfruit.service.catalog.CategoryService;
import com.group6.freshfruit.service.catalog.ProductService;
import com.group6.freshfruit.service.catalog.ProductVariantService;
import com.group6.freshfruit.service.inventory.PurchaseReceiptService;
import com.group6.freshfruit.service.inventory.SupplierService;

/** Cảnh báo giá vốn tối đa trước khi duyệt đơn lấy hàng từ hai lô khác giá (chạy trên DB thật, tự hoàn tác). */
@Transactional
@Tag("db")
@SpringBootTest
class OrderCostWarningDbTest {

    @Autowired PurchaseReceiptService receipts;
    @Autowired SupplierService suppliers;
    @Autowired CategoryService categories;
    @Autowired ProductService products;
    @Autowired ProductVariantService variants;
    @Autowired CartService cart;
    @Autowired AddressService addresses;
    @Autowired OrderService orders;
    @Autowired JdbcClient jdbc;
    @Autowired jakarta.persistence.EntityManager em;

    @Test
    @SuppressWarnings("unchecked")
    void warnsOnlyWhenSomeLotCostsMoreThanTheCeiling() {
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var today = DocumentCode.homNay();

        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new ProductRequest("SP " + suffix, "", category, plant, List.of()));
        Long sku = variants.create(product, BigDecimal.ONE, "kg", null, null);
        variants.setPrice(sku, new BigDecimal("50000"), owner);
        variants.setSelling(sku, true);
        products.setSelling(product, true);
        em.flush();

        // Lô nhập trước nhưng hạn xa (10 kg, +20 ngày); lô nhập sau hạn gần (4 kg, +5 ngày).
        suppliers.setProducts(supplier, new SupplierProductsRequest(List.of(product)));
        Long receipt = receipts.create(new PurchaseReceiptRequest(supplier, List.of(
                new PurchaseReceiptLineRequest(product, new BigDecimal("10"), new BigDecimal("14000"), today.minusDays(1), today.plusDays(20)),
                new PurchaseReceiptLineRequest(product, new BigDecimal("4"), new BigDecimal("10000"), today, today.plusDays(5)))), staff);
        var lines = (List<Map<String, Object>>) receipts.get(receipt).get("dong");
        for (var line : lines) {
            receipts.check(((Number) line.get("id")).longValue(), new LineCheckRequest(true, null, null), staff);
        }
        lines = (List<Map<String, Object>>) receipts.get(receipt).get("dong");
        long farLot = ((Number) lines.get(0).get("lo_id")).longValue();
        long nearLot = ((Number) lines.get(1).get("lo_id")).longValue();

        long shop = jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(owner).query(Long.class).single();
        long zone = ((Number) ((List<Map<String, Object>>) addresses.deliveryOptions().get("vung")).get(0).get("id")).longValue();
        jdbc.sql("""
                INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders)
                VALUES (?, '07:00:01', '07:00:02', 1000) ON DUPLICATE KEY UPDATE max_orders = 1000, is_active = 1""").param(shop).update();
        Long slot = jdbc.sql("SELECT id FROM delivery_slots WHERE shop_id = ? AND start_time = '07:00:01' AND end_time = '07:00:02'")
                .param(shop).query(Long.class).single();
        long addr = addresses.create(new AddressRequest("Người nhận", "0912345678", "1 Phố Thử", zone), customer);

        // 6 gói 1 kg: 4 gói lô gần hạn giá vốn 10.000, 2 gói lô xa giá vốn 14.000.
        cart.add(new CartItemRequest(sku, 6), customer, null);
        long order = orders.place(new PlaceOrderRequest(addr, "cod", "m-" + suffix), customer);

        assertTrue(orders.costWarning(order).isEmpty(), "chưa đặt giá vốn tối đa thì không cảnh báo");

        variants.setCostCeiling(sku, new BigDecimal("12000"));
        var warnings = orders.costWarning(order);
        assertEquals(1, warnings.size());
        var lots = (List<Map<String, Object>>) warnings.get(0).get("lo");
        assertEquals(2, lots.size(), "liệt kê cả lô không vượt để chủ shop thấy toàn đơn");
        assertEquals(1L, lots.stream().filter(l -> (Boolean) l.get("vuot")).count());
        assertEquals(0, new BigDecimal("14000").compareTo((BigDecimal) lots.stream().filter(l -> (Boolean) l.get("vuot")).findFirst().orElseThrow().get("gia_von")));

        variants.setCostCeiling(sku, new BigDecimal("14000"));
        assertTrue(orders.costWarning(order).isEmpty(), "giá vốn bằng giá trần chưa tính là vượt");

        variants.setCostCeiling(sku, null);
        assertTrue(orders.costWarning(order).isEmpty(), "bỏ giá trần thì hết cảnh báo");
    }
}

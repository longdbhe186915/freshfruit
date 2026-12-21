package com.group6.freshfruit.service.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.dto.cart.AddComboToCartRequest;
import com.group6.freshfruit.dto.inventory.AddSupplierRequest;
import com.group6.freshfruit.dto.inventory.SupplierProductsRequest;
import com.group6.freshfruit.dto.account.AddressRequest;
import com.group6.freshfruit.dto.refund.ApproveRefundRequest;
import com.group6.freshfruit.dto.cart.CartItemRequest;
import com.group6.freshfruit.dto.delivery.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.refund.ConfirmRefundRequest;
import com.group6.freshfruit.dto.order.LineCheckRequest;
import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
import com.group6.freshfruit.dto.inventory.ReceiveReturnRequest;
import com.group6.freshfruit.dto.inventory.ReturnToStockRequest;
import com.group6.freshfruit.dto.inventory.StockOutRequest;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.dto.complaint.TaoKhieuNaiRequest;
import com.group6.freshfruit.repository.promotion.ComboRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository;
import com.group6.freshfruit.util.DocumentCode;
import com.group6.freshfruit.util.TimeUtil;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.account.AddressService;
import com.group6.freshfruit.service.cart.CartService;
import com.group6.freshfruit.service.catalog.CategoryService;
import com.group6.freshfruit.service.catalog.ProductService;
import com.group6.freshfruit.service.catalog.ProductVariantService;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import com.group6.freshfruit.service.delivery.DeliveryService;
import com.group6.freshfruit.service.inventory.InventoryService;
import com.group6.freshfruit.service.inventory.PurchaseReceiptService;
import com.group6.freshfruit.service.inventory.ReturnToStockService;
import com.group6.freshfruit.service.inventory.StockOutService;
import com.group6.freshfruit.service.inventory.SupplierService;
import com.group6.freshfruit.service.order.OrderService;
import com.group6.freshfruit.service.payment.PaymentService;
import com.group6.freshfruit.service.refund.RefundService;
import com.group6.freshfruit.service.shop.StoreHours;
import com.group6.freshfruit.service.shop.StoreHoursService;

/** Kiểm thử báo cáo doanh thu trên DB MySQL thật và các trigger/bảng thực tế (mỗi test tự hoàn tác). */
@Tag("db")
@SpringBootTest
@Transactional
class RevenueReportDbTest {

    @Autowired RevenueReportService reportService;
    @Autowired PurchaseReceiptService receipts;
    @Autowired SupplierService suppliers;
    @Autowired CategoryService categories;
    @Autowired ProductService products;
    @Autowired ProductVariantService variants;
    @Autowired ComboRepository combos;
    @Autowired VoucherRepository vouchers;
    @Autowired CartService cart;
    @Autowired AddressService addresses;
    @Autowired OrderService orders;
    @Autowired StockOutService stockOut;
    @Autowired DeliveryService delivery;
    @Autowired ReturnToStockService returnToStock;
    @Autowired KhieuNaiService complaints;
    @Autowired RefundService refunds;
    @Autowired PaymentService payments;
    @Autowired InventoryService inventory;
    @Autowired JdbcClient jdbc;
    @Autowired EntityManager em;
    @MockitoBean StoreHoursService storeHours;

    private static void assertDelta(String expected, BigDecimal after, BigDecimal before, String label) {
        BigDecimal delta = after.subtract(before);
        assertEquals(0, new BigDecimal(expected).compareTo(delta),
                label + ": expected delta " + expected + " but was " + delta);
    }

    @Test
    void liveRailwayDatabaseReportRunsCleanlyAndFlagsHistoricalAnomalies() {
        LocalDate todayVn = LocalDate.now(TimeUtil.VN);
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        var dto = reportService.report(todayVn.minusDays(5), todayVn, owner);

        assertEquals("Asia/Ho_Chi_Minh", dto.bo_loc().mui_gio());
        assertEquals("Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế", dto.tong().ghi_chu_chi_phi());

        // Kiểm tra tổng chi tiết theo ngày và theo sản phẩm khớp tuyệt đối với các thẻ tổng.
        BigDecimal dNet = dto.theo_ngay().stream().map(r -> r.doanh_thu_thuan()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pNet = dto.theo_san_pham().stream().map(r -> r.doanh_thu_thuan()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dLoss = dto.theo_ngay().stream().map(r -> r.ton_that()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pLoss = dto.theo_san_pham().stream().map(r -> r.ton_that()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, dto.tong().doanh_thu_thuan().compareTo(dNet));
        assertEquals(0, dto.tong().doanh_thu_thuan().compareTo(pNet));
        assertEquals(0, dto.tong().ton_that_hang().compareTo(dLoss));
        assertEquals(0, dto.tong().ton_that_hang().compareTo(pLoss));

        // Lỗi g/kg có phiếu packing gốc làm bằng chứng được đối soát, vẫn công khai giá gốc và giá dùng tính.
        assertFalse(dto.canh_bao().gia_von_da_doi_soat().isEmpty());
        for (var correction : dto.canh_bao().gia_von_da_doi_soat()) {
            assertEquals(0, correction.gia_von_goc().divide(new BigDecimal("1000"))
                    .compareTo(correction.gia_von_doi_soat()));
        }
        assertFalse(dto.canh_bao().co_canh_bao_gia_von(), "đã có bằng chứng giá vốn chuẩn");
    }

    @Test
    @SuppressWarnings("unchecked")
    void endToEndFlowsAcross500gComboVoucherReturnLossPrepaidAndCrossMonthRefund() {
        when(storeHours.doc()).thenReturn(StoreHours.MAC_DINH);
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        long customerId = jdbc.sql("SELECT id FROM users WHERE email = ?").param(customer).query(Long.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String driver = jdbc.sql("SELECT email FROM users WHERE phone = '0900000004'").query(String.class).single();
        long driverId = jdbc.sql("SELECT id FROM users WHERE email = ?").param(driver).query(Long.class).single();
        long shop = jdbc.sql("SELECT shop_id FROM users WHERE email = ?").param(owner).query(Long.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        LocalDate todayVn = LocalDate.now(TimeUtil.VN);

        var before = reportService.report(todayVn, todayVn, owner);

        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Hà Nội"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new ProductRequest("Táo " + suffix, "", category, plant, List.of()));
        Long sku500 = variants.create(product, new BigDecimal("0.5"), "kg", null, null);
        Long sku1kg = variants.create(product, BigDecimal.ONE, "kg", null, null);
        variants.setSelling(sku500, true);
        variants.setSelling(sku1kg, true);
        variants.setPrice(sku500, new BigDecimal("75000"), owner);
        variants.setPrice(sku1kg, new BigDecimal("150000"), owner);
        variants.setSelling(sku500, true);
        variants.setSelling(sku1kg, true);
        products.setSelling(product, true);
        em.flush();

        // Giá nhập 80.000đ/kg -> 500g = 40.000đ, 1kg = 80.000đ.
        suppliers.setProducts(supplier, new SupplierProductsRequest(List.of(product)));
        Long receipt = receipts.create(new PurchaseReceiptRequest(supplier, List.of(
                new PurchaseReceiptLineRequest(product, new BigDecimal("30"), new BigDecimal("80000"), todayVn.minusDays(1), todayVn.plusDays(10)))), staff);
        long lineId = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("id")).longValue();
        receipts.check(lineId, new LineCheckRequest(true, null, null), staff);
        long lot = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("lo_id")).longValue();

        long comboId = combos.insert(shop, "Combo " + suffix, "Thử nghiệm", new BigDecimal("200000"), "active");
        combos.thayThanhPhan(comboId, Map.of(sku500, 1, sku1kg, 1)); // Vốn combo = 40k + 80k = 120k

        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        long voucherId = vouchers.insert(shop, "RPT" + suffix.toUpperCase(), "Giảm 25k", "fixed",
                new BigDecimal("25000"), null, BigDecimal.ZERO, 10, null, nowUtc.minusHours(1), nowUtc.plusDays(1), "active");
        vouchers.luu(customerId, voucherId);

        var zoneKey = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO delivery_zones (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days) VALUES (?, ?, 20000, 1000000, 0, 1)")
                .params(shop, "RptZone " + suffix).update(zoneKey);
        long addr = addresses.create(new AddressRequest("Khách BCT", "0912345678", "12 Phố Huế", zoneKey.getKey().longValue()), customer);
        jdbc.sql("INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders) VALUES (?, '07:00:01', '07:00:02', 1000) ON DUPLICATE KEY UPDATE max_orders = 1000, is_active = 1")
                .param(shop).update();
        LocalDate dDate = todayVn.plusDays(1);

        // Đơn 1 (COD): 2 gói 500g (150k) + 1 Combo (200k) - voucher 25k = 325k tiền hàng + 20k ship = 345k; vốn 2*40k + 120k = 200k.
        cart.add(new CartItemRequest(sku500, 2), customer, null);
        cart.addCombo(new AddComboToCartRequest(comboId, 1), customer, null);
        long deliveredOrder = orders.place(new PlaceOrderRequest(addr, "cod", "r1-" + suffix, voucherId, 0), customer);
        orders.approve(deliveredOrder, owner);
        long s1 = stockOut.export(deliveredOrder, new StockOutRequest(), staff);
        deliverSuccess(s1, driverId, driver, new BigDecimal("345000"));
        orders.confirmReceived(deliveredOrder, customer); // delivered -> completed không tăng doanh thu lần 2

        // Đơn 2 (COD giao thất bại, hoàn kho: xuất 3 gói 500g @40k, nhận 3, đạt 2, hỏng 1 -> tổn thất 40k).
        cart.add(new CartItemRequest(sku500, 3), customer, null);
        long returnOrder = orders.place(new PlaceOrderRequest(addr, "cod", "r2-" + suffix), customer);
        orders.approve(returnOrder, owner);
        long s2 = stockOut.export(returnOrder, new StockOutRequest(), staff);
        delivery.assign(s2, driverId);
        delivery.handOver(s2, driverId, assignedAt(s2));
        delivery.start(s2, driver);
        delivery.finish(s2, new CompleteDeliveryRequest("failed", "refused", null, "Khách từ chối", null), driver);
        delivery.requestReturn(s2, new ReturnToStockRequest("Hoàn kho", 1L), staff);
        returnToStock.receive(s2, new ReceiveReturnRequest(List.of(new ReceiveReturnRequest.Dong(lot, sku500, 3, 2)), "Hỏng 1 gói"), staff);

        // Đơn 3 (Online trả trước chưa giao): 1 gói 1kg (150k + 20k ship = 170k) -> chưa tính doanh thu!
        cart.add(new CartItemRequest(sku1kg, 1), customer, null);
        long prepaidOrder = orders.place(new PlaceOrderRequest(addr, "online", "r3-" + suffix), customer);
        payments.giaLap(payments.taoLink(prepaidOrder, customer).get("ma_giao_dich"), "thanh_cong", customer);
        orders.approve(prepaidOrder, owner);

        // Đơn 4 (Online trả trước rồi hủy và hoàn đủ 170k): doanh thu 0, không làm doanh thu âm!
        cart.add(new CartItemRequest(sku1kg, 1), customer, null);
        long cancelledPrepaid = orders.place(new PlaceOrderRequest(addr, "online", "r4-" + suffix), customer);
        payments.giaLap(payments.taoLink(cancelledPrepaid, customer).get("ma_giao_dich"), "thanh_cong", customer);
        orders.cancel(cancelledPrepaid, "Đổi ý", customer);
        long prepayRefundId = refunds.approve(new ApproveRefundRequest(cancelledPrepaid, null, null, "Hoàn đơn hủy"), owner);
        refunds.complete(prepayRefundId, new ConfirmRefundRequest("FT-PRE", "https://example.test/proof.png"), owner);

        // Hao hụt thô trong kho 0.25kg @ 80k = 20.000đ.
        inventory.create(new StockSlipRequest("hao_hut", lot, null, null, new BigDecimal("0.25"), null, "Hỏng trong kho"), staff);

        // Khiếu nại + hoàn 50.000đ cho đơn 1: ở trạng thái approved (Chờ hoàn) trước khi chuyển tiền.
        long oiSku500 = jdbc.sql("SELECT id FROM order_items WHERE order_id = ? AND variant_id = ?")
                .params(deliveredOrder, sku500).query(Long.class).single();
        long complaintId = complaints.create(
                new TaoKhieuNaiRequest(deliveredOrder, "missing", "Hỏng nhẹ 1 gói", List.of(new TaoKhieuNaiRequest.Dong(oiSku500, 1)), List.of()),
                customer);
        long itemRefundId = refunds.approve(new ApproveRefundRequest(deliveredOrder, complaintId, new BigDecimal("50000"), "Hoàn 50k"), owner);

        // Kiểm tra khi đang approved (chưa chuyển khoản) trên kỳ hôm nay:
        var pendingSnap = reportService.report(todayVn, todayVn, owner);
        assertDelta("325000", pendingSnap.tong().doanh_thu_hang(), before.tong().doanh_thu_hang(), "gross sales");
        assertDelta("0", pendingSnap.tong().hoan_tien_hang(), before.tong().hoan_tien_hang(), "approved chưa giảm doanh thu");
        assertDelta("200000", pendingSnap.tong().gia_von(), before.tong().gia_von(), "COGS 500g + combo");
        assertDelta("40000", pendingSnap.tong().ton_that_hoan(), before.tong().ton_that_hoan(), "return loss 1*40k");
        assertDelta("20000", pendingSnap.tong().ton_that_kho(), before.tong().ton_that_kho(), "raw loss 0.25*80k");
        assertDelta("65000", pendingSnap.tong().lai_lo_gop(), before.tong().lai_lo_gop(), "profit 325k-200k-60k");
        assertDelta("50000", pendingSnap.dong_tien().cho_hoan(), before.dong_tien().cho_hoan(), "pending refund");
        assertDelta("15000", pendingSnap.tong().lai_du_kien_sau_hoan(), before.tong().lai_du_kien_sau_hoan(), "expected profit after pending");
        assertDelta("80000", pendingSnap.tong().hang_nhan_hoan_dat_gia_tri(), before.tong().hang_nhan_hoan_dat_gia_tri(), "return_in good stock");
        assertDelta("170000", pendingSnap.dong_tien().khach_tra_truoc_chua_giao(), before.dong_tien().khach_tra_truoc_chua_giao(), "online prepaid undelivered");
        assertDelta("685000", pendingSnap.dong_tien().tien_thuc_thu(), before.dong_tien().tien_thuc_thu(), "cash in");
        assertDelta("170000", pendingSnap.dong_tien().tien_thuc_hoan(), before.dong_tien().tien_thuc_hoan(), "cancelled prepay refund");
        assertDelta("20000", pendingSnap.van_chuyen().phi_ship_thu_don_giao(), before.van_chuyen().phi_ship_thu_don_giao(), "ship collected on delivered");
        assertDelta("20000", pendingSnap.van_chuyen().phi_ship_hoan(), before.van_chuyen().phi_ship_hoan(), "ship refunded on cancel");

        List<String> cleanOrderNos = jdbc.sql("SELECT order_no FROM orders WHERE id IN (:ids)")
                .param("ids", List.of(deliveredOrder, returnOrder)).query(String.class).list();
        assertFalse(pendingSnap.canh_bao().thieu_gia_von().stream()
                .anyMatch(w -> cleanOrderNos.contains(w.ma_don())));

        // Xác nhận hoàn tiền đơn 1 và đẩy mốc completed_at sang 2099-07-02 để kiểm hoàn khác tháng -> doanh thu thuần âm & không lỗ kép.
        refunds.complete(itemRefundId, new ConfirmRefundRequest("FT-PART", "https://example.test/proof2.png"), owner);
        LocalDateTime july02Utc = LocalDateTime.of(2099, 7, 2, 4, 0);
        jdbc.sql("UPDATE order_refunds SET completed_at = ? WHERE id = ?").params(july02Utc, itemRefundId).update();

        var julyReport = reportService.report(LocalDate.of(2099, 7, 1), LocalDate.of(2099, 7, 5), owner);
        assertEquals(0, BigDecimal.ZERO.compareTo(julyReport.tong().doanh_thu_hang()));
        assertEquals(0, new BigDecimal("50000").compareTo(julyReport.tong().hoan_tien_hang()));
        assertEquals(0, new BigDecimal("-50000").compareTo(julyReport.tong().doanh_thu_thuan()));
        assertEquals(0, BigDecimal.ZERO.compareTo(julyReport.tong().gia_von()));
        assertEquals(0, BigDecimal.ZERO.compareTo(julyReport.tong().ton_that_hang()));
        assertEquals(0, new BigDecimal("-50000").compareTo(julyReport.tong().lai_lo_gop()));
        assertTrue(julyReport.canh_bao().hoan_khac_ky());
    }

    private void deliverSuccess(long shipmentId, long driverId, String driverEmail, BigDecimal codAmount) {
        delivery.assign(shipmentId, driverId);
        delivery.handOver(shipmentId, driverId, assignedAt(shipmentId));
        delivery.start(shipmentId, driverEmail);
        delivery.finish(shipmentId, new CompleteDeliveryRequest("success", null, List.of("/images/hero-fruit-basket.webp"), null, codAmount), driverEmail);
    }

    private Instant assignedAt(long shipmentId) {
        return Instant.parse(jdbc.sql("SELECT DATE_FORMAT(assigned_at, '%Y-%m-%dT%H:%i:%s.%fZ') FROM shipments WHERE id = ?")
                .param(shipmentId).query(String.class).single());
    }
}

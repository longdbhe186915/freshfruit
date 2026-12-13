package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DatHangRequest;
import com.group6.freshfruit.dto.DiaChiRequest;
import com.group6.freshfruit.dto.DongGioHangRequest;
import com.group6.freshfruit.dto.DongPhieuMuaRequest;
import com.group6.freshfruit.dto.HoanTatGiaoRequest;
import com.group6.freshfruit.dto.XuatKhoRequest;
import com.group6.freshfruit.dto.KiemTraRequest;
import com.group6.freshfruit.dto.PhieuKhoRequest;
import com.group6.freshfruit.dto.PhieuMuaRequest;
import com.group6.freshfruit.dto.SanPhamRequest;
import com.group6.freshfruit.dto.ThemNhaCungCapRequest;
import com.group6.freshfruit.util.MaChungTu;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** Luồng khách: giỏ → đặt đơn → giữ tồn → duyệt hoặc hủy → nhả tồn, chạy trên DB thật và tự hoàn tác. */
@Transactional
@Tag("db")
@SpringBootTest
class DonHangLuongTest {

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
    // Mock không làm gì = luôn mở cửa, để test không phụ thuộc giờ chạy.
    @MockitoBean GioMoCuaService gioMoCua;

    @Test
    void cartOrderApproveAndCancel() {
        String staff = jdbc.sql("SELECT email FROM users WHERE phone = '0900000003'").query(String.class).single();
        String customer = jdbc.sql("SELECT email FROM users WHERE phone = '0900000005'").query(String.class).single();
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000002'").query(String.class).single();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // Hàng bán: 1 sản phẩm, SKU 1 kg giá 50.000, nhập 10 kg và đóng gói 5 gói.
        Long supplier = suppliers.create(new ThemNhaCungCapRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new SanPhamRequest("SP " + suffix, "", category, plant, List.of()));
        Long sku = variants.create(product, BigDecimal.ONE, "kg");
        variants.setPrice(sku, new BigDecimal("50000"), owner);
        variants.setSelling(sku, true);
        products.setSelling(product, true);
        em.flush(); // JPA ghi giá và trạng thái trước khi SQL thuần đọc
        var today = MaChungTu.homNay();
        Long receipt = receipts.create(new PhieuMuaRequest(supplier,
                List.of(new DongPhieuMuaRequest(product, new BigDecimal("10"), new BigDecimal("20000"), today.minusDays(1), today.plusDays(9), ""))), staff);
        long lineId = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("id")).longValue();
        receipts.check(lineId, new KiemTraRequest(new BigDecimal("10"), BigDecimal.ZERO, null), staff);
        long lot = ((Number) ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0).get("lo_id")).longValue();
        kho.create(new PhieuKhoRequest("dong_goi", lot, sku, 5, null, null, null), staff);

        // Địa chỉ vùng cấp cuối đầu tiên.
        var options = addresses.deliveryOptions();
        var firstZone = (Map<?, ?>) ((List<?>) options.get("vung")).get(0);
        long zone = ((Number) firstZone.get("id")).longValue();
        long addr = addresses.create(new DiaChiRequest("Người nhận", "0912345678", "1 Phố Thử", zone), customer);
        long lead = ((Number) firstZone.get("so_ngay_chuan_bi")).longValue();
        boolean slots = ((Number) firstZone.get("dung_khung_gio")).intValue() == 1;
        Long slot = slots ? ((Number) ((Map<?, ?>) ((List<?>) options.get("khung_gio")).get(0)).get("id")).longValue() : null;
        var date = today.plusDays(Math.max(lead, 1));

        assertThrows(LoiApiException.class, () -> cart.add(new DongGioHangRequest(sku, 6), customer), "vượt tồn 5");
        cart.add(new DongGioHangRequest(sku, 2), customer);
        cart.add(new DongGioHangRequest(sku, 1), customer);
        assertEquals(3, ((Number) cart.items(customer).get(0).get("so_luong")).intValue());

        assertThrows(LoiApiException.class, () -> orders.place(new DatHangRequest(addr, slot, date, "online", "o-" + suffix), customer), "chưa mở đơn online");
        long order = orders.place(new DatHangRequest(addr, slot, date, "cod", "k-" + suffix), customer);
        assertEquals(order, orders.place(new DatHangRequest(addr, slot, date, "cod", "k-" + suffix), customer), "cùng khóa thì cùng đơn");
        assertEquals("pending_confirm", orders.detail(order).get("trang_thai"));
        assertEquals(0, cart.items(customer).size(), "giỏ được xóa sau khi đặt");
        long free = ((Number) jdbc.sql("SELECT available FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single()).longValue();
        assertEquals(2, free, "5 gói - 3 giữ cho đơn");

        // Hủy: tồn được nhả lại.
        orders.cancel(order, "đổi ý", customer);
        assertEquals("cancelled", orders.detail(order).get("trang_thai"));
        assertEquals(5L, jdbc.sql("SELECT available FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single());
        assertThrows(LoiApiException.class, () -> orders.approve(order, owner), "đơn đã hủy không duyệt được");

        // Duyệt đơn mới.
        cart.add(new DongGioHangRequest(sku, 2), customer);
        long second = orders.place(new DatHangRequest(addr, slot, date, "cod", "k2-" + suffix), customer);
        orders.approve(second, owner);
        assertEquals("confirmed", orders.detail(second).get("trang_thai"));
        assertThrows(LoiApiException.class, () -> orders.cancel(second, null, customer), "đã duyệt thì khách không hủy");

        // Xuất kho: quét sai QR bị chặn, quét đúng thì đơn sang đã xuất kho và có vận đơn.
        assertEquals(1, export.queue().stream().filter(q -> ((Number) q.get("don_id")).longValue() == second).count());
        String lotCode = jdbc.sql("SELECT lot_code FROM lots WHERE id = ?").param(lot).query(String.class).single();
        assertThrows(LoiApiException.class, () -> export.export(second, new XuatKhoRequest(List.of(new XuatKhoRequest.Quet(lot, "sai"))), staff));
        long shipment = export.export(second, new XuatKhoRequest(List.of(new XuatKhoRequest.Quet(lot, "FF-" + lotCode))), staff);
        assertEquals("shipped_out", orders.detail(second).get("trang_thai"));
        assertEquals(3L, jdbc.sql("SELECT on_hand FROM v_stock_by_lot_variant WHERE lot_id = ? AND variant_id = ?").params(lot, sku).query(Long.class).single(), "xuất 2 gói, còn 3");

        // Giao hàng: chưa phân công thì không bắt đầu được; thất bại rồi giao lại; thành công cần ảnh.
        String driver = jdbc.sql("SELECT email FROM users WHERE phone = '0900000004'").query(String.class).single();
        long driverId = jdbc.sql("SELECT id FROM users WHERE phone = '0900000004'").query(Long.class).single();
        assertThrows(LoiApiException.class, () -> delivery.start(shipment, driver));
        delivery.assign(shipment, driverId);
        delivery.start(shipment, driver);
        assertEquals("delivering", orders.detail(second).get("trang_thai"));
        delivery.finish(shipment, new HoanTatGiaoRequest("failed", "customer_absent", null, "không có nhà"), driver);
        delivery.start(shipment, driver);
        assertThrows(RuntimeException.class, () -> delivery.finish(shipment, new HoanTatGiaoRequest("success", null, List.of(), null), driver), "giao thành công cần ảnh");
        delivery.finish(shipment, new HoanTatGiaoRequest("success", null, List.of("/uploads/x.jpg"), null), driver);
        assertEquals("delivered", orders.detail(second).get("trang_thai"));
        assertEquals("paid", orders.detail(second).get("thanh_toan"), "COD thu tiền khi giao");
        orders.confirmReceived(second, customer);
        assertEquals("completed", orders.detail(second).get("trang_thai"));
    }
}

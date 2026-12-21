package com.group6.freshfruit.service.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.order.LineCheckRequest;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.inventory.AddSupplierRequest;
import com.group6.freshfruit.dto.inventory.SupplierProductsRequest;
import com.group6.freshfruit.dto.inventory.UpdateSupplierRequest;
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
import com.group6.freshfruit.service.catalog.CategoryService;
import com.group6.freshfruit.service.catalog.ProductService;
import com.group6.freshfruit.service.catalog.ProductVariantService;

/** Chạy luồng kho thật trên DB (trigger và view thật). Mỗi test tự hoàn tác, không để lại dữ liệu. */
@Tag("db")
@SpringBootTest
@Transactional
class InventoryFlowTest {

    static final String STAFF = "staff@freshfruit.test";

    @Autowired PurchaseReceiptService receipts;
    @Autowired BatchService lots;
    @Autowired InventoryService kho;
    @Autowired SupplierService suppliers;
    @Autowired CategoryService categories;
    @Autowired ProductService products;
    @Autowired ProductVariantService variants;
    @Autowired JdbcClient jdbc;

    static BigDecimal kg(String v) { return new BigDecimal(v); }

    static StockSlipRequest slip(String type, Long lot, Long sku, Integer qty, String kg, Integer count, String reason) {
        return new StockSlipRequest(type, lot, sku, qty, kg == null ? null : new BigDecimal(kg), count, reason);
    }

    long stockOf(long lotId, long skuId) {
        return kho.stock().stream().filter(r -> ((Number) r.get("lo_id")).longValue() == lotId && ((Number) r.get("sku_id")).longValue() == skuId)
                .mapToLong(r -> ((Number) r.get("thuc_te")).longValue()).findFirst().orElse(0);
    }

    /** Dựng gói đã đóng (SKU 1 kg) bằng phiếu kho ghi thẳng: đóng gói do đặt đơn ghi, không còn thao tác riêng của nhân viên. */
    void pack(long lot, long sku, int qty) {
        long userId = jdbc.sql("SELECT id FROM users WHERE email = ?").param(STAFF).query(Long.class).single();
        long shop = jdbc.sql("SELECT shop_id FROM users WHERE id = ?").param(userId).query(Long.class).single();
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO stock_documents (shop_id, doc_no, doc_type_code, created_by) VALUES (?, ?, 'packing', ?)")
                .params(shop, DocumentCode.tao("PK"), userId).update(key);
        jdbc.sql("""
                INSERT INTO stock_document_lines (document_id, lot_id, variant_id, quantity_delta, kg_delta, unit_cost_snapshot)
                SELECT ?, lt.id, ?, ?, ?, ROUND(lt.unit_cost_per_kg, 2) FROM lots lt WHERE lt.id = ?""")
                .params(key.getKey().longValue(), sku, qty, qty, lot).update();
    }

    @Test
    void receiveCheckDisposeAndAdjust() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Long supplier = suppliers.create(new AddSupplierRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        Long product = products.save(null, new ProductRequest("SP " + suffix, "", category, null, List.of()));
        assertNotNull(products.get(product).loai_cay_id(), "không chọn loại cây thì nhận loại mặc định");
        Long sku = variants.create(product, BigDecimal.ONE, "kg", null, null);

        var today = DocumentCode.homNay();
        suppliers.setProducts(supplier, new SupplierProductsRequest(List.of(product)));
        Long receipt = (long) receipts.create(new PurchaseReceiptRequest(supplier,
                List.of(new PurchaseReceiptLineRequest(product, kg("10"), kg("20000"), today.minusDays(1), today.plusDays(5)))), STAFF);
        var line = ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0);
        assertNull(line.get("lo_id"), "chưa kiểm thì chưa có lô");

        assertThrows(ApiException.class, () -> suppliers.create(new AddSupplierRequest(("ncc " + suffix).toUpperCase(), "09" + (long) (Math.random() * 1e8), "x")),
                "trùng tên không phân biệt hoa thường");
        assertThrows(ApiException.class, () -> suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, false, null, null, null)),
                "còn dòng chưa kiểm chất lượng thì chưa ngừng hợp tác");

        // Thêm kèm hợp đồng: sai thì không tạo, đúng thì lưu cả ba trường.
        assertThrows(ApiException.class, () -> suppliers.create(new AddSupplierRequest("Hd " + suffix, "09" + (long) (Math.random() * 1e8), "x", "http://a.vn", null, null)), "thêm với link http");
        Long withContractId = suppliers.create(new AddSupplierRequest("Hd " + suffix, "09" + (long) (Math.random() * 1e8), "x", "https://drive.google.com/x", "2026-12-01", null));
        var created = suppliers.list().stream().filter(x -> x.id().equals(withContractId)).findFirst().orElseThrow();
        assertEquals("https://drive.google.com/x", created.hop_dong_url());
        assertEquals("2026-12-01", created.ngay_ky());
        assertNull(created.het_han());

        // Hợp đồng: link https, hiệu lực không trước ngày ký, null giữ nguyên, chuỗi rỗng xóa.
        assertThrows(ApiException.class, () -> suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, null, "http://a.vn/x", null, null)), "không nhận http thường");
        assertThrows(ApiException.class, () -> suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, null, "https://", null, null)), "link rỗng sau https://");
        assertThrows(ApiException.class, () -> suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, null, null, "2026-12-10", "2026-12-01")), "hết hạn trước ngày ký");
        suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, null, " https://drive.google.com/drive/folders/abc ", "2026-12-01", "2027-12-01"));
        var withContract = suppliers.list().stream().filter(x -> x.id().equals(supplier)).findFirst().orElseThrow();
        assertEquals("https://drive.google.com/drive/folders/abc", withContract.hop_dong_url());
        assertEquals("2026-12-01", withContract.ngay_ky());
        assertEquals("2027-12-01", withContract.het_han());
        assertThrows(ApiException.class, () -> suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, null, null, "2028-01-01", null)), "ngày ký mới sau hiệu lực cũ");
        suppliers.update(supplier, new UpdateSupplierRequest("NCC " + suffix + " moi", null, null, null, null, null, null));
        assertEquals("2027-12-01", suppliers.list().stream().filter(x -> x.id().equals(supplier)).findFirst().orElseThrow().het_han(), "null giữ nguyên");
        suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, null, "", "", ""));
        var cleared = suppliers.list().stream().filter(x -> x.id().equals(supplier)).findFirst().orElseThrow();
        assertNull(cleared.hop_dong_url());
        assertNull(cleared.ngay_ky());
        assertNull(cleared.het_han());
        assertEquals(1, suppliers.list().stream().filter(x -> x.id().equals(supplier)).findFirst().orElseThrow().so_phieu());
        var history = suppliers.receiptsOf(supplier);
        assertEquals(1, history.size());
        assertEquals(1, ((Number) history.get(0).get("chua_kiem")).intValue());

        long lineId = ((Number) line.get("id")).longValue();

        // Link hợp đồng của phiếu: một link https, rỗng là xóa; lập phiếu kèm link và ngày giao.
        assertNull(receipts.get(receipt).get("hop_dong_url"));
        assertThrows(ApiException.class, () -> receipts.saveContractLink(receipt, "http://a.vn/x"), "không nhận http thường");
        assertThrows(ApiException.class, () -> receipts.saveContractLink(receipt, "javascript:alert(1)"), "không nhận javascript:");
        assertThrows(ApiException.class, () -> receipts.saveContractLink(receipt, "https://a.vn/x y"), "không nhận khoảng trắng");
        assertEquals("https://drive.google.com/file/d/abc", receipts.saveContractLink(receipt, " https://drive.google.com/file/d/abc "));
        assertEquals("https://drive.google.com/file/d/abc", receipts.get(receipt).get("hop_dong_url"));
        assertEquals("https://drive.google.com/file/d/abc", suppliers.receiptsOf(supplier).get(0).get("hop_dong_url"), "lịch sử mua của nhà cung cấp thấy link");
        assertEquals(1, receipts.list().stream().filter(r -> ((Number) r.get("id")).longValue() == receipt).map(r -> ((Number) r.get("chua_kiem")).intValue()).findFirst().orElseThrow(), "danh sách báo số dòng chưa kiểm");
        assertNull(receipts.saveContractLink(receipt, ""));
        assertNull(receipts.get(receipt).get("hop_dong_url"));
        Long other = suppliers.create(new AddSupplierRequest("Kh " + suffix, "09" + (long) (Math.random() * 1e8), "x"));
        Long product2 = products.save(null, new ProductRequest("SP2 " + suffix, "", category, null, List.of()));
        suppliers.setProducts(other, new SupplierProductsRequest(List.of(product2)));
        assertThrows(ApiException.class, () -> receipts.create(new PurchaseReceiptRequest(other,
                List.of(new PurchaseReceiptLineRequest(product2, kg("1"), kg("1000"), today.minusDays(1), today.plusDays(5))), null, today.minusDays(1)), STAFF), "hạn giao ở quá khứ");
        Long linked = (long) receipts.create(new PurchaseReceiptRequest(other,
                List.of(new PurchaseReceiptLineRequest(product2, kg("1"), kg("1000"), today.minusDays(1), today.plusDays(5))),
                "https://drive.google.com/x", today.plusDays(3)), STAFF);
        assertEquals("https://drive.google.com/x", receipts.get(linked).get("hop_dong_url"));
        assertEquals(today.plusDays(3).toString(), receipts.get(linked).get("han_giao"));

        // Ngày giao phải trước hạn kết thúc của phiếu.
        assertThrows(ApiException.class, () -> receipts.create(new PurchaseReceiptRequest(other,
                List.of(new PurchaseReceiptLineRequest(product2, kg("1"), kg("1000"), null, today.plusDays(5))), null, today.plusDays(5)), STAFF), "ngày giao trùng hạn kết thúc");

        // Bỏ trống ngày thu hoạch thì lấy ngày lập phiếu, nên hạn kết thúc phải sau hôm nay.
        Long noHarvest = (long) receipts.create(new PurchaseReceiptRequest(other,
                List.of(new PurchaseReceiptLineRequest(product2, kg("1"), kg("1000"), null, today.plusDays(5)))), STAFF);
        assertEquals(today.toString(), ((List<Map<String, Object>>) receipts.get(noHarvest).get("dong")).get(0).get("ngay_thu_hoach"));
        assertThrows(ApiException.class, () -> receipts.create(new PurchaseReceiptRequest(other,
                List.of(new PurchaseReceiptLineRequest(product2, kg("1"), kg("1000"), null, today))), STAFF), "hạn kết thúc phải sau ngày lập phiếu");

        // Nhân viên nhập hạn sử dụng riêng lúc kiểm (không phải hạn kết thúc giao hàng): bắt buộc khi có kg đạt, lô lấy hạn này.
        long noHarvestLine = ((Number) ((List<Map<String, Object>>) receipts.get(noHarvest).get("dong")).get(0).get("id")).longValue();
        assertThrows(ApiException.class, () -> receipts.check(noHarvestLine, new LineCheckRequest(true, null, today.plusDays(3)), STAFF), "hạn thật sớm hơn phiếu mà không có lý do");
        assertThrows(ApiException.class, () -> receipts.check(noHarvestLine, new LineCheckRequest(true, null, today.minusDays(1)), STAFF), "hạn sử dụng đã quá hạn");
        receipts.check(noHarvestLine, new LineCheckRequest(true, "bao bì ghi sớm", today.plusDays(3)), STAFF);
        var checkedLine = ((List<Map<String, Object>>) receipts.get(noHarvest).get("dong")).get(0);
        assertEquals(today.plusDays(3).toString(), checkedLine.get("han_dung_lo"), "lô lấy hạn sử dụng nhân viên nhập");
        assertEquals(today.plusDays(5).toString(), checkedLine.get("han_dung"), "dòng phiếu giữ hạn sử dụng chủ shop nhập");

        // Không đạt: từ chối cả dòng, cần lý do, không sinh lô.
        Long rejected = (long) receipts.create(new PurchaseReceiptRequest(other,
                List.of(new PurchaseReceiptLineRequest(product2, kg("1"), kg("1000"), null, today.plusDays(5)))), STAFF);
        long rejectedLine = ((Number) ((List<Map<String, Object>>) receipts.get(rejected).get("dong")).get(0).get("id")).longValue();
        assertThrows(ApiException.class, () -> receipts.check(rejectedLine, new LineCheckRequest(false, "", null), STAFF), "không đạt thì cần lý do");
        receipts.check(rejectedLine, new LineCheckRequest(false, "dập nát", null), STAFF);
        var rejectedRow = ((List<Map<String, Object>>) receipts.get(rejected).get("dong")).get(0);
        assertEquals(null, rejectedRow.get("lo_id"), "không đạt thì không sinh lô");
        assertEquals(0, kg("0").compareTo((BigDecimal) rejectedRow.get("kg_dat")));
        assertEquals(0, kg("1").compareTo((BigDecimal) rejectedRow.get("kg_khong_dat")));

        // Đạt: nhận cả dòng.
        receipts.check(lineId, new LineCheckRequest(true, null, today.plusDays(7)), STAFF);
        assertThrows(ApiException.class, () -> receipts.check(lineId, new LineCheckRequest(true, null, null), STAFF), "chỉ kiểm một lần");
        assertEquals(0, ((Number) suppliers.receiptsOf(supplier).get(0).get("chua_kiem")).intValue());
        suppliers.update(supplier, new UpdateSupplierRequest(null, null, null, false, null, null, null));

        line = ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0);
        long lot = ((Number) line.get("lo_id")).longValue();
        assertEquals(0, kg("10").compareTo((BigDecimal) lots.get(lot).get("kg_dat")));

        pack(lot, sku, 5);
        assertEquals(5, stockOf(lot, sku));
        kho.create(slip("hao_hut", lot, null, null, "1", null, "héo"), STAFF);
        assertThrows(ApiException.class, () -> kho.create(slip("hao_hut", lot, null, null, "1", null, null), STAFF), "hao hụt cần lý do");

        kho.create(slip("huy", lot, sku, 2, null, null, "hỏng"), STAFF);
        assertEquals(3, stockOf(lot, sku));
        assertThrows(ApiException.class, () -> kho.create(slip("huy", lot, sku, 4, null, null, "hỏng"), STAFF), "vượt tồn");
        kho.create(slip("dieu_chinh", lot, sku, null, null, 10, "đếm lại"), STAFF);
        assertEquals(10, stockOf(lot, sku));

        assertEquals(0, kg("5").compareTo((BigDecimal) lots.get(lot).get("kg_da_dong")));
        assertTrue(kho.docs().stream().anyMatch(d -> "hao_hut".equals(d.get("loai"))));
        assertEquals(1, ((List<?>) kho.doc(((Number) kho.docs().get(0).get("id")).longValue()).get("dong")).size());
    }
}

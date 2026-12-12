package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.DongPhieuMuaRequest;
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
import org.springframework.transaction.annotation.Transactional;

/** Chạy luồng kho thật trên DB (trigger và view thật). Mỗi test tự hoàn tác, không để lại dữ liệu. */
@Tag("db")
@SpringBootTest
@Transactional
class KhoLuongTest {

    static final String STAFF = "staff@freshfruit.test";

    @Autowired PhieuMuaService receipts;
    @Autowired LoService lots;
    @Autowired KhoService kho;
    @Autowired NhaCungCapService suppliers;
    @Autowired DanhMucService categories;
    @Autowired SanPhamService products;
    @Autowired BienTheService variants;
    @Autowired JdbcClient jdbc;

    static BigDecimal kg(String v) { return new BigDecimal(v); }

    static PhieuKhoRequest slip(String type, Long lot, Long sku, Integer qty, String kg, Integer count, String reason) {
        return new PhieuKhoRequest(type, lot, sku, qty, kg == null ? null : new BigDecimal(kg), count, reason);
    }

    long stockOf(long lotId, long skuId) {
        return kho.stock().stream().filter(r -> ((Number) r.get("lo_id")).longValue() == lotId && ((Number) r.get("sku_id")).longValue() == skuId)
                .mapToLong(r -> ((Number) r.get("thuc_te")).longValue()).findFirst().orElse(0);
    }

    @Test
    void receiveCheckPackDisposeAndAdjust() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Long supplier = suppliers.create(new ThemNhaCungCapRequest("NCC " + suffix, "09" + (long) (Math.random() * 1e8), "Địa chỉ thử"));
        Long category = categories.create("DM " + suffix, null);
        long plant = jdbc.sql("SELECT id FROM plant_types ORDER BY id LIMIT 1").query(Long.class).single();
        Long product = products.save(null, new SanPhamRequest("SP " + suffix, "", category, plant, List.of()));
        Long sku = variants.create(product, BigDecimal.ONE, "kg");

        var today = MaChungTu.homNay();
        Long receipt = (long) receipts.create(new PhieuMuaRequest(supplier,
                List.of(new DongPhieuMuaRequest(product, kg("10"), kg("20000"), today.minusDays(1), today.plusDays(5), ""))), STAFF);
        var line = ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0);
        assertNull(line.get("lo_id"), "chưa kiểm thì chưa có lô");

        long lineId = ((Number) line.get("id")).longValue();
        assertThrows(LoiApiException.class, () -> receipts.check(lineId, new KiemTraRequest(kg("8"), kg("3"), "hỏng"), STAFF), "đạt cộng không đạt vượt nhập");
        assertThrows(LoiApiException.class, () -> receipts.check(lineId, new KiemTraRequest(kg("8"), kg("2"), ""), STAFF), "không đạt thì cần lý do");
        receipts.check(lineId, new KiemTraRequest(kg("8"), kg("2"), "dập"), STAFF);
        assertThrows(LoiApiException.class, () -> receipts.check(lineId, new KiemTraRequest(kg("8"), kg("2"), "dập"), STAFF), "chỉ kiểm một lần");

        line = ((List<Map<String, Object>>) receipts.get(receipt).get("dong")).get(0);
        long lot = ((Number) line.get("lo_id")).longValue();
        assertEquals(0, kg("8").compareTo((BigDecimal) lots.get(lot).get("kg_dat")));

        kho.create(slip("dong_goi", lot, sku, 5, null, null, null), STAFF);
        assertEquals(5, stockOf(lot, sku));
        assertThrows(LoiApiException.class, () -> kho.create(slip("dong_goi", lot, sku, 4, null, null, null), STAFF), "chỉ còn 3 kg");
        kho.create(slip("hao_hut", lot, null, null, "1", null, "héo"), STAFF);
        assertThrows(LoiApiException.class, () -> kho.create(slip("hao_hut", lot, null, null, "1", null, null), STAFF), "hao hụt cần lý do");

        kho.create(slip("huy", lot, sku, 2, null, null, "hỏng"), STAFF);
        assertEquals(3, stockOf(lot, sku));
        assertThrows(LoiApiException.class, () -> kho.create(slip("huy", lot, sku, 4, null, null, "hỏng"), STAFF), "vượt tồn");
        kho.create(slip("dieu_chinh", lot, sku, null, null, 10, "đếm lại"), STAFF);
        assertEquals(10, stockOf(lot, sku));

        assertEquals(0, kg("5").compareTo((BigDecimal) lots.get(lot).get("kg_da_dong")));
        assertTrue(kho.docs().stream().anyMatch(d -> "hao_hut".equals(d.get("loai"))));
        assertEquals(1, ((List<?>) kho.doc(((Number) kho.docs().get(0).get("id")).longValue()).get("dong")).size());
    }
}

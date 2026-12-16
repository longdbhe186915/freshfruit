package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.HarvestRequest.*;
import com.group6.freshfruit.dto.FarmRequest.*;
import com.group6.freshfruit.dto.CropSeasonRequest;
import com.group6.freshfruit.dto.FarmLogRequest;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.group6.freshfruit.repository.FarmRepository.DanhSach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Tag("db")
@SpringBootTest
@Transactional(readOnly = true)
class CultivationDataTest {
    @Autowired FarmService farm;
    @Autowired CropSeasonService seasons;
    @Autowired FarmLogService records;
    @Autowired HarvestService harvest;
    @Autowired BatchService warehouse;
    @Autowired TraceabilityService trace;

    @Test
    @Transactional
    void maVaBanGiaoKhongTonTai() {
        assertTrue(trace.deliveries("missing", "unknown@example.test").isEmpty());
        assertTrue(trace.find("missing-" + java.util.UUID.randomUUID()).isEmpty());
        assertThrows(ApiException.class, () -> harvest.receive(-1, java.math.BigDecimal.ONE, "test", null));
        assertThrows(ApiException.class, () -> harvest.publicTrace(-1, true));
    }

    @Test
    void danhMuc() {
        for (DanhSach list : DanhSach.values()) checkPage(farm.page(list, 1, 10, ""));
    }

    @Test
    void tienDoVaGhiNhan() {
        checkPage(seasons.page(1, 10, ""));
        checkPage(records.page(null, "incident", 1, 10, ""));
    }

    @Test
    void deXuatVaLo() {
        checkPage(harvest.proposals(1, 10, "thu hoạch"));
        checkPage(harvest.lots(1, 10, ""));
    }

    @Test
    void tuChoiPhaiCoLyDo() {
        assertThrows(ApiException.class, () ->
                harvest.decide(0, new QuyetDinh("rejected", "  "), null));
    }

    @Test
    void khongTaoQrChoLoKhongTonTai() {
        assertThrows(ApiException.class, () -> harvest.createQr(-1));
    }

    @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;

    @Test
    @Transactional
    void tuGiongDenKhoVaPhieuMinhChung() {
        String key = java.util.UUID.randomUUID().toString().substring(0, 8);
        String owner = jdbc.sql("SELECT email FROM users WHERE phone = '0900000006'").query(String.class).single();
        String field = jdbc.sql("SELECT email FROM users WHERE phone = '0900000007'").query(String.class).single();
        long type = jdbc.sql("SELECT plant_type_id FROM products WHERE plant_type_id IS NOT NULL LIMIT 1").query(Long.class).single();
        long house = farm.createGreenhouse(new NhaKinh(key, key, BigDecimal.TEN, ""));
        String generated = jdbc.sql("SELECT code FROM greenhouses WHERE id=?").param(house).query(String.class).single();
        assertTrue(generated.startsWith("NK-"));
        farm.updateGreenhouse(house, new NhaKinh("KHAC", key, BigDecimal.TEN, ""));
        assertEquals(generated, jdbc.sql("SELECT code FROM greenhouses WHERE id=?").param(house).query(String.class).single());
        var request = new QuyTrinh(type, key, "", List.of(new GiaiDoan("Ra quả", 5, "", "", "", "")));
        long procedure = farm.createProcedure(request);
        long variety = farm.createVariety(new GiongCay(type, key, new BigDecimal("1.25"), procedure, "Mô tả", 5, null));
        LocalDate day = LocalDate.now(TimeUtil.VN);
        long cycle = seasons.create(new CropSeasonRequest(house, variety, procedure, day.minusDays(5), day));
        farm.updateVariety(variety, new GiongCay(type, key, new BigDecimal("1.25"), procedure, "Mô tả", 5, "Tưới"));
        assertFalse(seasons.detail(cycle).containsKey("seed_source"));
        assertEquals(12, ((Number) seasons.detail(cycle).get("planned_plants")).intValue());
        long other = farm.createGreenhouse(new NhaKinh(null, key + "B", BigDecimal.TEN, ""));
        var blank = new FarmLogRequest(null, null, null, null, null, null, null, null, null, null, null);
        long future = seasons.create(new CropSeasonRequest(other, variety, procedure, day.plusDays(1), day.plusDays(6)));
        records.close(future, blank, owner);
        assertEquals("cancelled", seasons.detail(future).get("status_code"));
        future = seasons.create(new CropSeasonRequest(other, variety, procedure, day.plusDays(1), day.plusDays(6)));
        seasons.approve(future, owner);
        records.close(future, blank, owner);
        assertEquals("cancelled", seasons.detail(future).get("status_code"));
        long failed = seasons.create(new CropSeasonRequest(other, variety, procedure, day.minusDays(5), day));
        seasons.approveMany(List.of(failed, cycle), owner);
        long stage = jdbc.sql("SELECT id FROM procedure_stages WHERE procedure_id = ?").param(procedure).query(Long.class).single();
        records.diary(cycle, new FarmLogRequest(stage, List.of("Tưới nước"), null, null, null, null, null, null,
                "Riêng tư", List.of("/uploads/garden.jpg", "/uploads/private.jpg"), null), field);
        var entry = new FarmLogRequest(stage, List.of("Tỉa lá"), null,null,null,null,null,null,"Lá già",List.of(), null);
        records.batch(List.of(new FarmLogRequest.Dong(cycle, entry), new FarmLogRequest.Dong(failed, entry)), field);
        long incident = records.report(failed, entry, field);
        jdbc.sql("UPDATE farm_records SET recorded_at=UTC_TIMESTAMP()-INTERVAL 8 DAY WHERE id=?").param(incident).update();
        assertEquals("1", records.incident(incident).get("overdue").toString());
        records.resolve(incident, entry, owner);
        assertEquals("resolved", records.incident(incident).get("incident_status_code"));
        assertThrows(ApiException.class, () -> records.close(failed, blank, owner));
        records.close(failed, entry, owner);
        assertEquals("cancelled", seasons.detail(failed).get("status_code"));
        assertEquals(0, jdbc.sql("SELECT occupies_greenhouse FROM crop_cycles WHERE id=?").param(failed).query(Integer.class).single());
        assertThrows(ApiException.class, () -> records.diary(failed, entry, field));
        assertThrows(ApiException.class, () -> records.diary(cycle, new FarmLogRequest(stage, List.of("Bón phân"),
                null,null,null,null,null,null,null,List.of(),null), field));
        assertThrows(ApiException.class, () -> records.diary(cycle, new FarmLogRequest(stage, List.of("Tỉa lá"),
                null,null,null,null,null,null,null,List.of(),day.plusDays(1) + "T10:00"), field));
        var backdated = new FarmLogRequest(stage, List.of("Tỉa lá"), null,null,null,null,null,null,"Bổ sung",List.of(), day.minusDays(1) + "T12:00");
        records.diary(cycle, backdated, field);
        assertThrows(ApiException.class, () -> records.diary(cycle, backdated, field));
        long proposal = harvest.propose(cycle, new DeXuat("Đã chín"), field);
        harvest.decide(proposal, new QuyetDinh("approved", null), owner);
        assertThrows(ApiException.class, () -> records.diary(cycle, new FarmLogRequest(null, null, null, null, null, null,
                null, null, " ", List.of(), null, "Nuôi trái"), field));
        for (String note : List.of("Tưới sáng", "Tỉa lá chiều")) {
            records.diary(cycle, new FarmLogRequest(null, null, null, null, null, null, null, null,
                    note, List.of("/uploads/new.jpg"), day.minusDays(1) + "T15:00", "Nuôi trái"), field);
        }
        assertTrue(seasons.detail(cycle).toString().contains("Nuôi trái"));
        long product = ((Number) harvest.productsOf(cycle).getFirst().get("id")).longValue();
        long afterApproval = records.report(cycle, entry, field);
        assertThrows(ApiException.class, () -> harvest.harvest(cycle,
                new ThuHoach(proposal, product, day, day.plusDays(5), BigDecimal.ONE, false, List.of()), field));
        records.resolve(afterApproval, entry, owner);
        assertThrows(ApiException.class, () -> harvest.harvest(cycle,
                new ThuHoach(proposal, product, day, day, BigDecimal.ONE, false, List.of()), field));
        long rejected = harvest.harvest(cycle, new ThuHoach(proposal, product, day, day.plusDays(5), BigDecimal.ONE, false, List.of()), field);
        long first = harvest.handOver(rejected, new BanGiao(BigDecimal.ONE, TimeUtil.sangVn(TimeUtil.nowUtc()), null), field);
        assertThrows(ApiException.class, () -> harvest.receive(first, BigDecimal.ZERO, field, null));
        harvest.receive(first, BigDecimal.ZERO, field, "Hỏng");
        assertEquals(0, ((BigDecimal) harvest.lot(rejected).get("accepted_kg")).signum());
        long next = harvest.propose(cycle, new DeXuat("Đợt cuối"), field);
        harvest.decide(next, new QuyetDinh("approved", null), owner);
        long lot = harvest.harvest(cycle, new ThuHoach(next, product, day, day.plusDays(5), BigDecimal.TEN, true,
                List.of("/uploads/fruit.jpg")), field);
        long transfer = harvest.handOver(lot, new BanGiao(BigDecimal.TEN, null, null), field);
        assertThrows(ApiException.class, () -> harvest.handOver(lot, new BanGiao(BigDecimal.ONE, TimeUtil.sangVn(TimeUtil.nowUtc()), null), field));
        var accepted = new BigDecimal("9.750");
        harvest.receive(transfer, accepted, field, "Dập");
        var stock = warehouse.get(lot);
        assertEquals("thu_hoach", stock.get("nguon"));
        assertEquals(harvest.lot(lot).get("lot_code"), stock.get("ma_lo"));
        assertEquals(product, ((Number) stock.get("product_id")).longValue());
        assertEquals(day.toString(), stock.get("ngay_thu_hoach"));
        assertEquals(day.plusDays(5).toString(), stock.get("han_dung"));
        assertEquals(0, accepted.compareTo((BigDecimal) stock.get("kg_dat")));
        assertNull(stock.get("gia_nhap_kg"));
        String previewCode = harvest.lot(lot).get("qr_code").toString();
        assertTrue(trace.find(previewCode).isEmpty());
        assertTrue(trace.preview(previewCode).isPresent());
        var variant = (java.util.Map<?, ?>) ((List<?>) stock.get("sku")).getFirst();
        long skuId = ((Number) variant.get("id")).longValue();
        assertEquals("", warehouse.label(lot, skuId).get("qr_code"));
        assertThrows(ApiException.class, () -> warehouse.label(lot, -1));
        harvest.publicTrace(lot, true);
        assertEquals(previewCode, warehouse.label(lot, skuId).get("qr_code"));
        String code = harvest.lot(lot).get("qr_code").toString();
        var proof = trace.find(code).orElseThrow().toString();
        assertFalse(trace.find(code).orElseThrow().containsKey("seed_source"));
        assertTrue(proof.contains("Nuôi trái") && proof.contains("Tưới sáng") && proof.contains("Tỉa lá chiều"));
        assertTrue(proof.contains("new.jpg") && proof.contains("fruit.jpg"));
        assertFalse(proof.contains("private.jpg") || proof.contains("Riêng tư"));
        harvest.publicTrace(lot, false);
        assertEquals("", warehouse.label(lot, skuId).get("qr_code"));
        assertTrue(trace.find(code).isEmpty());
    }

    private void checkPage(Map<String, Object> page) {
        var data = assertInstanceOf(List.class, page.get("data"));
        var meta = assertInstanceOf(Map.class, page.get("meta"));
        assertTrue(((Number) meta.get("tong")).longValue() >= data.size());
    }
}

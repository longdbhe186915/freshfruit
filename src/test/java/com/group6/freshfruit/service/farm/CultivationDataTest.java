package com.group6.freshfruit.service.farm;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.farm.HarvestRequest.*;
import com.group6.freshfruit.dto.farm.FarmRequest.*;
import com.group6.freshfruit.dto.farm.CropSeasonRequest;
import com.group6.freshfruit.dto.farm.FarmLogRequest;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.group6.freshfruit.repository.farm.FarmRepository.DanhSach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import com.group6.freshfruit.dto.catalog.ProductRequest;
import com.group6.freshfruit.dto.inventory.CostPriceRequest;
import com.group6.freshfruit.service.catalog.CategoryService;
import com.group6.freshfruit.service.catalog.ProductService;
import com.group6.freshfruit.service.inventory.BatchService;

@Tag("db")
@SpringBootTest
@Transactional(readOnly = true)
class CultivationDataTest {
    @Autowired FarmService farm;

    @Autowired ProductService products;
    @Autowired CategoryService categories;

    private long gardenProduct(String name) {
        long category=jdbc.sql("SELECT id FROM categories WHERE name='Nhà vườn'").query(Long.class).single();
        return products.save(null,new com.group6.freshfruit.dto.catalog.ProductRequest(name,"Mô tả",category,null,List.of()));
    }

    @Test @Transactional
    void protectGarden() {
        long id=jdbc.sql("SELECT id FROM categories WHERE name='Nhà vườn'").query(Long.class).single();
        assertThrows(ApiException.class,()->categories.delete(id));
    }

    @Test @Transactional
    void externalProductHasNoVariety() {
        long category=categories.create("Outside"+System.nanoTime(),"");
        long id=products.save(null,new com.group6.freshfruit.dto.catalog.ProductRequest("Ngoài"+System.nanoTime(),"",category,null,List.of()));
        assertEquals(0,jdbc.sql("SELECT COUNT(*) FROM plant_varieties WHERE product_id=?").param(id).query(Integer.class).single());
    }

    @Test @Transactional
    void pendingVariety() throws Exception {
        String name="Garden"+System.nanoTime();
        long id=gardenProduct(name);
        long variety=jdbc.sql("SELECT id FROM plant_varieties WHERE product_id=? AND is_active=0 AND expected_growth_days IS NULL").param(id).query(Long.class).single();
        assertThrows(ApiException.class,()->farm.setVarietyActive(variety,true));
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel.template("giong-cay")))){
            assertTrue(java.util.stream.StreamSupport.stream(book.getSheetAt(0).spliterator(),false).anyMatch(row->row.getCell(1).toString().equals(name)));
        }
    }

    @Autowired FarmExcelService excel;

    private org.springframework.mock.web.MockMultipartFile workbook(String kind, String[][]... sheets) throws Exception {
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel.template(kind)));
            var out=new java.io.ByteArrayOutputStream()){
            for(int i=0;i<sheets.length;i++){
                int row=1;
                for(String[] values:sheets[i]){
                    var line=book.getSheetAt(i).createRow(row++);
                    for(int col=0;col<values.length;col++) line.createCell(col).setCellValue(values[col]);
                }
            }
            book.write(out);
            return new org.springframework.mock.web.MockMultipartFile("file","test.xlsx","application/octet-stream",out.toByteArray());
        }
    }

    @Test
    @Transactional
    void excelRoundTrip() throws Exception {
        var sql = jdbc;
        String key="XLS"+System.nanoTime();
        String kind="nha-kinh";
        var bad=workbook(kind,new String[][]{{key,"100"},{key,"100"},{"invalid","-4"}});
        assertFalse(excel.process(kind,bad,true).saved());
        var file=workbook(kind,new String[][]{{key,"100"}});
        assertFalse(excel.process(kind,file,false).saved());
        assertTrue(excel.process(kind,file,true).saved());
        assertFalse(excel.process(kind,file,true).saved());
        String type="Ban đầu";
        kind="quy-trinh-canh-tac";
        String product=Long.toString(gardenProduct(key));
        var proc=workbook(kind,new String[][]{{"A",key+" · Trồng",type}},new String[][]{{"A","1","Gieo","3"},{"A","2","Chăm sóc","5"}});
        assertTrue(excel.process(kind,proc,true).saved());
        String procedure=sql.sql("SELECT id FROM cultivation_procedures WHERE name=?").param(key+" · Trồng").query(String.class).single();
        kind="giong-cay";
        var data=workbook(kind,new String[][]{{product,key,"2","8","Một lần",procedure}});
        assertFalse(excel.process(kind,workbook(kind,new String[][]{{product,key,"2","8","Nhiều lần",procedure}}),true).saved());
        var imported=excel.process(kind,data,true);
        assertTrue(imported.saved(),imported.lines().toString());
        assertFalse(excel.process(kind,data,true).saved());
        String variety=sql.sql("SELECT id FROM plant_varieties WHERE product_id=?").param(product).query(String.class).single();
        String house=sql.sql("SELECT id FROM greenhouses WHERE name=?").param(key).query(String.class).single();
        kind="mua-vu";
        String day=LocalDate.now(TimeUtil.VN).toString();
        assertTrue(excel.process(kind,workbook(kind,new String[][]{{house,variety,day}}),true).saved());
        long cycle=sql.sql("SELECT id FROM crop_cycles WHERE variety_id=?").param(variety).query(Long.class).single();
        var ids=sql.sql("SELECT id FROM crop_cycle_stages WHERE crop_cycle_id=? ORDER BY seq").param(cycle).query(Long.class).list();
        assertEquals(2,ids.size());
        String user=sql.sql("SELECT email FROM users LIMIT 1").query(String.class).single();
        seasons.approve(cycle,user);
        assertEquals(ids.getFirst().longValue(), ((Number)seasons.detail(cycle).get("active_stage_id")).longValue());
        assertThrows(ApiException.class, () -> records.transition(cycle,ids.getFirst(),new FarmLogRequest.Transition("start",null)));
        assertThrows(ApiException.class, () -> records.transition(cycle,ids.getFirst(),new FarmLogRequest.Transition("skip","Thử nghiệm")));
        var complete = new FarmLogRequest.Transition("complete",null);
        for (Long step : ids) {
            if (step.equals(ids.getLast())) {
                assertNull(seasons.detail(cycle).get("active_stage_id"));
                var early = new FarmLogRequest(null,null,null,null,null,null,null,null,"Tưới cây",List.of(),null,step);
                assertThrows(ApiException.class, () -> records.diary(cycle,early,user));
                sql.sql("UPDATE crop_cycle_stages SET planned_start_date=? WHERE id=?").params(LocalDate.parse(day),step).update();
                assertEquals(step.longValue(), ((Number)seasons.detail(cycle).get("active_stage_id")).longValue());
            }
            assertThrows(ApiException.class, () -> records.transition(cycle,step,complete));
            records.diary(cycle,new FarmLogRequest(null,null,null,null,null,null,null,null,"Tưới cây",List.of(),null,step),user);
            records.transition(cycle,step,complete);
        }
        long denied=harvest.propose(cycle,new DeXuat(HarvestService.SINGLE),user);
        assertEquals("pending",seasons.detail(cycle).get("proposal_status"));
        assertThrows(ApiException.class,()->harvest.propose(cycle,new DeXuat(HarvestService.SINGLE),user));
        harvest.decide(denied,new QuyetDinh("rejected","Chưa chín",null),user);
        assertEquals("rejected",seasons.detail(cycle).get("proposal_status"));
        long proposal=harvest.propose(cycle,new DeXuat(HarvestService.SINGLE),user);
        harvest.decide(proposal,new QuyetDinh("approved",null,false),user);
        long lot=harvest.harvest(cycle,new ThuHoach(proposal,null,LocalDate.parse(day),LocalDate.parse(day).plusDays(7),BigDecimal.ONE,List.of()),user);
        assertEquals("completed",seasons.detail(cycle).get("status_code"));
        assertEquals(LocalDate.parse(day).plusDays(7).toString(),harvest.lot(lot).get("expires_on"));
        assertEquals(0,sql.sql("SELECT occupies_greenhouse FROM crop_cycles WHERE id=?").param(cycle).query(Integer.class).single());
    }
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
                harvest.decide(0, new QuyetDinh("rejected","  ",null), null));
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
        long house = farm.createGreenhouse(new NhaKinh(key, key, BigDecimal.TEN, ""));
        String generated = jdbc.sql("SELECT code FROM greenhouses WHERE id=?").param(house).query(String.class).single();
        assertTrue(generated.startsWith("NK-"));
        farm.updateGreenhouse(house, new NhaKinh("KHAC", key, BigDecimal.TEN, ""));
        assertEquals(generated, jdbc.sql("SELECT code FROM greenhouses WHERE id=?").param(house).query(String.class).single());
        long link=gardenProduct(key);
        var request = new QuyTrinh("initial", key+" · Trồng", "", List.of(new GiaiDoan("Ra quả", 5, "", "", "", "")));
        long procedure = farm.createProcedure(request);
        String photo = "/uploads/" + java.util.UUID.randomUUID() + ".jpg";
        jdbc.sql("INSERT INTO product_images(product_id,url,is_primary) VALUES (?,?,1)").params(link,photo).update();
        long variety=jdbc.sql("SELECT id FROM plant_varieties WHERE product_id=?").param(link).query(Long.class).single();
        long careProc=farm.createProcedure(new QuyTrinh("aftercare",key+" · care","",List.of(new GiaiDoan("Phục hồi",1,"","","",""),new GiaiDoan("Nuôi quả",2,"","","",""))));
        farm.updateVariety(variety,new GiongCay(new BigDecimal("1.25"),5,"multiple",procedure,careProc));
        jdbc.sql("INSERT INTO product_variants(product_id,sku,quantity,weight_unit_id,status_code) SELECT ?,?,quantity,weight_unit_id,'on_sale' FROM product_variants WHERE status_code='on_sale' LIMIT 1").params(link,key).update();
        LocalDate day = LocalDate.now(TimeUtil.VN);
        assertEquals(jdbc.sql("SELECT name FROM products WHERE id=?").param(link).query(String.class).single(),
                jdbc.sql("SELECT name FROM plant_varieties WHERE id=?").param(variety).query(String.class).single());
        assertThrows(ApiException.class, () -> farm.deleteProcedure(careProc));
        long cycle = seasons.create(new CropSeasonRequest(house, variety, procedure, day, day.plusDays(5)));
        assertThrows(ApiException.class, () -> farm.updateVariety(variety,new GiongCay(BigDecimal.ONE,5,"single",procedure,null)));
        assertThrows(ApiException.class, () -> farm.setVarietyActive(variety,false));
        farm.updateVariety(variety,new GiongCay(new BigDecimal("1.25"),5,"multiple",procedure,careProc));
        assertFalse(seasons.detail(cycle).containsKey("seed_source"));
        assertEquals(12, ((Number) seasons.detail(cycle).get("planned_plants")).intValue());
        long other = farm.createGreenhouse(new NhaKinh(null, key + "B", BigDecimal.TEN, ""));
        var blank = new FarmLogRequest(null, null, null, null, null, null, null, null, null, null, null);
        long future = seasons.create(new CropSeasonRequest(other, variety, careProc, day.plusDays(1), day.plusDays(6)));
        records.close(future, blank, owner);
        assertEquals("cancelled", seasons.detail(future).get("status_code"));
        future = seasons.create(new CropSeasonRequest(other, variety, procedure, day.plusDays(1), day.plusDays(6)));
        seasons.approve(future, owner);
        assertNull(seasons.detail(future).get("active_stage_id"));
        records.close(future, blank, owner);
        assertEquals("cancelled", seasons.detail(future).get("status_code"));
        long failed = seasons.create(new CropSeasonRequest(other, variety, procedure, day, day.plusDays(5)));
        seasons.approveMany(List.of(failed, cycle), owner);
        long stage = jdbc.sql("SELECT id FROM crop_cycle_stages WHERE crop_cycle_id=? ORDER BY seq LIMIT 1").param(cycle).query(Long.class).single();
        long otherStage = jdbc.sql("SELECT id FROM crop_cycle_stages WHERE crop_cycle_id=? ORDER BY seq LIMIT 1").param(failed).query(Long.class).single();
        assertEquals(stage, ((Number)seasons.detail(cycle).get("active_stage_id")).longValue());
        var entry = new FarmLogRequest(null,null,null,null,null,null,null,null,"Lá già",List.of(),null,stage);
        var second = new FarmLogRequest(null,null,null,null,null,null,null,null,"Lá già",List.of(),null,otherStage);
        assertThrows(ApiException.class, () -> records.diary(cycle, second, field));
        assertThrows(ApiException.class, () -> records.transition(cycle,stage,new FarmLogRequest.Transition("skip"," ")));
        records.batch(List.of(new FarmLogRequest.Dong(cycle, entry), new FarmLogRequest.Dong(failed, second)), field);
        long incident = records.report(failed, entry, field);
        var location = records.incident(incident);
        assertEquals(key, location.get("variety_name"));
        assertEquals(key + "B", location.get("greenhouse_name"));
        jdbc.sql("UPDATE farm_records SET recorded_at=UTC_TIMESTAMP()-INTERVAL 8 DAY WHERE id=?").param(incident).update();
        assertEquals("1", records.incident(incident).get("overdue").toString());
        assertEquals("handling",records.incident(incident).get("incident_status_code"));
        records.comment(incident,entry,owner);
        assertEquals("handling",records.incident(incident).get("incident_status_code"));
        var resolution = new FarmLogRequest(null,null,null,null,null,null,null,"resolved","Đã xử lý",List.of(),null);
        records.handle(incident, resolution, field);
        assertEquals("resolved", records.incident(incident).get("incident_status_code"));
        assertThrows(ApiException.class, () -> records.close(failed, blank, owner));
        assertThrows(ApiException.class, () -> records.close(failed, entry, owner));
        assertThrows(ApiException.class, () -> records.loss(failed, incident, entry, owner));
        long loss = records.report(failed, entry, field);
        assertThrows(ApiException.class, () -> records.loss(failed, loss, entry, owner));
        records.handle(loss, new FarmLogRequest(null,null,null,null,null,null,null,"unrecoverable","Cây chết",List.of(photo),null),field);
        assertThrows(ApiException.class, () -> records.loss(cycle, loss, entry, owner));
        records.loss(failed, loss, entry, owner);
        assertEquals("cancelled", seasons.detail(failed).get("status_code"));
        assertEquals(0, jdbc.sql("SELECT occupies_greenhouse FROM crop_cycles WHERE id=?").param(failed).query(Integer.class).single());
        assertThrows(ApiException.class, () -> records.diary(failed, entry, field));
        assertThrows(ApiException.class, () -> records.diary(cycle, new FarmLogRequest(null,null,null,null,null,null,null,null,
                "Ngày mai", List.of(), day.plusDays(1) + "T10:00",stage),field));
        assertThrows(ApiException.class, () -> records.diary(cycle, new FarmLogRequest(null,null,null,null,null,null,null,null,
                "Trước khi mở", List.of(),day.minusDays(6) + "T12:00",stage),field));
        var duplicate = new FarmLogRequest(null,null,null,null,null,null,null,null,"Trùng",List.of(), null,stage);
        records.diary(cycle, duplicate, field);
        assertThrows(ApiException.class, () -> records.diary(cycle, duplicate, field));
        assertThrows(ApiException.class, () -> harvest.propose(cycle, new DeXuat(HarvestService.MULTIPLE), field));
        assertThrows(ApiException.class, () -> records.diary(cycle, new FarmLogRequest(null, null, null, null, null, null,
                null, null, " ", List.of(), null, stage), field));
        for (String note : List.of("Tưới sáng", "Tỉa lá chiều")) {
            records.diary(cycle, new FarmLogRequest(null, null, null, null, null, null, null, null,
                    note, List.of("/uploads/new.jpg"), null, stage), field);
        }
        assertTrue(seasons.detail(cycle).toString().contains("Ra quả"));
        long product = ((Number) harvest.productsOf(cycle).getFirst().get("id")).longValue();
        records.transition(cycle,stage,new FarmLogRequest.Transition("complete", null));
        long proposal = harvest.propose(cycle, new DeXuat(HarvestService.MULTIPLE), field);
        assertThrows(ApiException.class,()->harvest.decide(proposal,new QuyetDinh("approved",null,null),owner));
        harvest.decide(proposal, new QuyetDinh("approved",null,false), owner);
        assertThrows(ApiException.class, () -> harvest.decide(proposal,new QuyetDinh("rejected","Đổi ý",null),owner));
        assertThrows(ApiException.class, () -> harvest.harvest(cycle,
                new ThuHoach(proposal,product,day.minusDays(1),day.plusDays(7),BigDecimal.ONE,List.of()), field));
        assertEquals("harvesting",seasons.detail(cycle).get("status_code"));
        assertThrows(ApiException.class,()->harvest.propose(cycle,new DeXuat(HarvestService.MULTIPLE),field));
        assertThrows(ApiException.class, () -> records.report(cycle, entry, field));

        assertThrows(ApiException.class, () -> harvest.harvest(cycle,
                new ThuHoach(proposal, product, day, day, BigDecimal.ONE, List.of()), field));
        long rejected = harvest.harvest(cycle, new ThuHoach(proposal, product, day,day.plusDays(7),BigDecimal.ONE, List.of()), field);

        var price=new com.group6.freshfruit.dto.inventory.CostPriceRequest(new BigDecimal("20000"));
        assertThrows(ApiException.class,()->harvest.handOver(rejected,new NhanKho(BigDecimal.ONE,null),field));
        warehouse.setCost(rejected,price);
        assertThrows(ApiException.class,()->warehouse.setCost(rejected,price));
        assertThrows(ApiException.class, () -> harvest.handOver(rejected,new NhanKho(BigDecimal.ZERO,null),field));
        harvest.handOver(rejected,new NhanKho(BigDecimal.ZERO,"Hỏng"),field);
        assertEquals(0, ((BigDecimal) harvest.lot(rejected).get("accepted_kg")).signum());
        var firstCare=seasons.detail(cycle);
        assertEquals("growing",firstCare.get("status_code"));
        assertEquals("harvested",firstCare.get("proposal_status"));
        assertEquals("Chăm sóc sau thu hoạch đợt 1 · Phục hồi",firstCare.get("active_stage_name"));
        long care=((Number)firstCare.get("active_stage_id")).longValue();
        assertThrows(ApiException.class,()->harvest.propose(cycle,new DeXuat(HarvestService.MULTIPLE),field));
        assertThrows(ApiException.class,()->records.diary(cycle,entry,field));
        records.diary(cycle,new FarmLogRequest(null,null,null,null,null,null,null,null,"Bón sau đợt một",List.of("/uploads/care1.jpg"),null,care),field);
        records.transition(cycle,care,new FarmLogRequest.Transition("complete",null));
        assertThrows(ApiException.class, () -> harvest.propose(cycle,new DeXuat(HarvestService.SINGLE),field));
        completeNextCare(cycle,field,day);
        long middleProposal=harvest.propose(cycle,new DeXuat(HarvestService.MULTIPLE),field);
        harvest.decide(middleProposal,new QuyetDinh("approved",null,false),owner);
        long newCare = farm.createProcedure(new QuyTrinh("aftercare",key+" · Sau mưa","",List.of(
                new GiaiDoan("Sau mưa",1,"","","",""),new GiaiDoan("Nuôi quả",2,"","","",""))));
        farm.updateVariety(variety,new GiongCay(new BigDecimal("1.25"),5,"multiple",procedure,newCare));
        long middle=harvest.harvest(cycle,new ThuHoach(middleProposal,null,day,day.plusDays(7),BigDecimal.ONE,List.of()),field);
        warehouse.setCost(middle,price);
        harvest.handOver(middle,new NhanKho(BigDecimal.ONE,null),field);
        var secondCare=seasons.detail(cycle);
        assertEquals("Chăm sóc sau thu hoạch đợt 2 · Sau mưa",secondCare.get("active_stage_name"));
        farm.updateVariety(variety,new GiongCay(new BigDecimal("1.25"),5,"multiple",procedure,careProc));
        assertEquals(secondCare.get("active_stage_id"),seasons.detail(cycle).get("active_stage_id"));
        assertThrows(ApiException.class, () -> farm.deleteProcedure(newCare));
        long care2=((Number)secondCare.get("active_stage_id")).longValue();
        assertNotEquals(care,care2);
        records.diary(cycle,new FarmLogRequest(null,null,null,null,null,null,null,null,"Tưới sau đợt hai",List.of("/uploads/care2.jpg"),null,care2),field);
        var middleTrace=trace.preview(harvest.lot(middle).get("qr_code").toString()).orElseThrow().toString();
        assertTrue(middleTrace.contains("Bón sau đợt một") && middleTrace.contains("care1.jpg"));
        assertFalse(middleTrace.contains("Tưới sau đợt hai") || middleTrace.contains("care2.jpg"));
        records.transition(cycle,care2,new FarmLogRequest.Transition("complete",null));
        completeNextCare(cycle,field,day);
        long next = harvest.propose(cycle, new DeXuat(HarvestService.MULTIPLE), field);
        harvest.decide(next, new QuyetDinh("approved",null,true), owner);
        assertThrows(ApiException.class, () -> records.diary(cycle, entry, field));
        assertThrows(ApiException.class, () -> harvest.harvest(cycle,new ThuHoach(next,product+1,day,day.plusDays(7),BigDecimal.ONE,List.of()),field));
        long lot = harvest.harvest(cycle, new ThuHoach(next, null, day,day.plusDays(7),BigDecimal.TEN,
                List.of("/uploads/fruit.jpg")), field);
        farm.updateVariety(variety,new GiongCay(new BigDecimal("1.25"),5,"single",procedure,null));
        warehouse.setCost(lot,price);
        var accepted = new BigDecimal("9.750");
        long transfer = harvest.handOver(lot,new NhanKho(accepted,"Dập"),field);
        assertThrows(ApiException.class, () -> harvest.handOver(lot,new NhanKho(accepted,"Dập"),field));
        assertThrows(ApiException.class, () -> harvest.receive(transfer,accepted,field,"Dập"));
        var stock = warehouse.get(lot);
        assertEquals(photo, stock.get("anh_dai_dien"));
        assertEquals("", stock.get("qr_code"));
        assertEquals("thu_hoach", stock.get("nguon"));
        assertEquals(harvest.lot(lot).get("lot_code"), stock.get("ma_lo"));
        assertEquals(product, ((Number) stock.get("product_id")).longValue());
        assertEquals(day.toString(), stock.get("ngay_thu_hoach"));
        assertEquals(day.plusDays(7).toString(), stock.get("han_dung"));
        assertEquals(0, accepted.compareTo((BigDecimal) stock.get("kg_dat")));
        assertEquals(0,price.gia_nhap_kg().compareTo((BigDecimal)stock.get("gia_nhap_kg")));
        String previewCode = harvest.lot(lot).get("qr_code").toString();
        assertTrue(trace.find(previewCode).isEmpty());
        assertTrue(trace.preview(previewCode).isPresent());
        var variant = (java.util.Map<?, ?>) ((List<?>) stock.get("sku")).getFirst();
        long skuId = ((Number) variant.get("id")).longValue();
        assertEquals("", warehouse.label(lot, skuId).get("qr_code"));
        assertThrows(ApiException.class, () -> warehouse.label(lot, -1));
        harvest.publicTrace(lot, true);
        assertEquals(previewCode, warehouse.get(lot).get("qr_code"));
        assertTrue(warehouse.list().stream().anyMatch(row -> previewCode.equals(row.get("qr_code"))));
        assertEquals(previewCode, warehouse.label(lot, skuId).get("qr_code"));
        String code = harvest.lot(lot).get("qr_code").toString();
        var proof = trace.find(code).orElseThrow().toString();
        assertFalse(trace.find(code).orElseThrow().containsKey("seed_source"));
        assertTrue(proof.contains("Ra quả") && proof.contains("Tưới sáng") && proof.contains("Tỉa lá chiều"));
        assertNull(seasons.detail(cycle).get("active_stage_id"));
        assertTrue(proof.contains("Chăm sóc sau thu hoạch đợt 2 · Sau mưa") && proof.contains("Tưới sau đợt hai") && proof.contains("care2.jpg"));
        assertTrue(proof.contains("new.jpg") && proof.contains("fruit.jpg"));
        assertFalse(proof.contains("private.jpg") || proof.contains("Riêng tư"));
        harvest.publicTrace(lot, false);
        assertEquals("", warehouse.label(lot, skuId).get("qr_code"));
        assertTrue(trace.find(code).isEmpty());
    }

    private void completeNextCare(long cycle,String field,LocalDate day) {
        assertNull(seasons.detail(cycle).get("active_stage_id"));
        assertEquals(1,jdbc.sql("UPDATE crop_cycle_stages SET planned_start_date=? WHERE crop_cycle_id=? AND status_code='pending' AND harvest_id IS NOT NULL")
                .params(day,cycle).update());
        var detail=seasons.detail(cycle);
        assertTrue(detail.get("active_stage_name").toString().contains("Nuôi quả"));
        long stage=((Number)detail.get("active_stage_id")).longValue();
        records.diary(cycle,new FarmLogRequest(null,null,null,null,null,null,null,null,"Nuôi quả",List.of(),null,stage),field);
        records.transition(cycle,stage,new FarmLogRequest.Transition("complete",null));
    }

    private void checkPage(Map<String, Object> page) {
        var data = assertInstanceOf(List.class, page.get("data"));
        var meta = assertInstanceOf(Map.class, page.get("meta"));
        assertTrue(((Number) meta.get("tong")).longValue() >= data.size());
    }
}

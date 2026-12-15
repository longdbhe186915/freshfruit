package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.HarvestRequest.QuyetDinh;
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
    @Autowired TraceabilityService trace;

    @Test
    @Transactional
    void maVaBanGiaoKhongTonTai() {
        assertTrue(trace.find("missing-" + java.util.UUID.randomUUID()).isEmpty());
        assertThrows(ApiException.class, () -> harvest.receive(-1, java.math.BigDecimal.ONE, "test"));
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

    private void checkPage(Map<String, Object> page) {
        var data = assertInstanceOf(List.class, page.get("data"));
        var meta = assertInstanceOf(Map.class, page.get("meta"));
        assertTrue(((Number) meta.get("tong")).longValue() >= data.size());
    }
}

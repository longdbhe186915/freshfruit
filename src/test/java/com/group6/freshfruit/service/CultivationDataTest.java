package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.ThuHoachRequest.QuyetDinh;
import com.group6.freshfruit.repository.TrangTraiRepository.DanhSach;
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
class CanhTacDuLieuTest {
    @Autowired TrangTraiService farm;
    @Autowired MuaVuService seasons;
    @Autowired GhiNhanService records;
    @Autowired ThuHoachService harvest;
    @Autowired TruyXuatService trace;

    @Test
    @Transactional
    void maVaBanGiaoKhongTonTai() {
        assertTrue(trace.find("missing-" + java.util.UUID.randomUUID()).isEmpty());
        assertThrows(LoiApiException.class, () -> harvest.receive(-1, java.math.BigDecimal.ONE, "test"));
        assertThrows(LoiApiException.class, () -> harvest.publicTrace(-1, true));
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
        assertThrows(LoiApiException.class, () ->
                harvest.decide(0, new QuyetDinh("rejected", "  "), null));
    }

    @Test
    void khongTaoQrChoLoKhongTonTai() {
        assertThrows(LoiApiException.class, () -> harvest.createQr(-1));
    }

    private void checkPage(Map<String, Object> page) {
        var data = assertInstanceOf(List.class, page.get("data"));
        var meta = assertInstanceOf(Map.class, page.get("meta"));
        assertTrue(((Number) meta.get("tong")).longValue() >= data.size());
    }
}

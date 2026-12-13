package com.group6.freshfruit.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/**
 * Múi giờ: người dùng nhập giờ Việt Nam, DB lưu UTC. Sai chỗ này thì voucher/chiến dịch lệch 7 giờ
 * (mở bán sớm hoặc hết hạn sớm), nên phải có test khoá hành vi.
 */
class ThoiGianTest {

    @Test
    void ngayTronDuocHieuLaNuaDemGioVietNam() {
        var utc = ThoiGian.docNgay("2030-06-01").orElseThrow();
        assertEquals(LocalDateTime.parse("2030-05-31T17:00"), utc);
    }

    @Test
    void gioPhutGiuNguyenPhanPhut() {
        var utc = ThoiGian.docNgay("2030-06-01T08:30").orElseThrow();
        assertEquals(LocalDateTime.parse("2030-06-01T01:30"), utc);
    }

    @Test
    void docLaiRaGioVietNamKhongLech() {
        assertEquals("2030-06-01T08:30", ThoiGian.sangVn(LocalDateTime.parse("2030-06-01T01:30")));
    }

    @Test
    void chuoiSaiDinhDangTraRong() {
        assertTrue(ThoiGian.docNgay("01/06/2030").isEmpty());
        assertTrue(ThoiGian.docNgay("").isEmpty());
        assertTrue(ThoiGian.docNgay(null).isEmpty());
    }
}

package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/** Ngày giao: số ngày chuẩn bị của vùng, mốc 2 giờ trước giờ đóng cửa, tối đa +7 ngày. */
class NgayGiaoTest {

    private static final LocalDate HOM_NAY = LocalDate.of(2026, 12, 15);
    private static final LocalTime DONG = LocalTime.of(21, 0);

    private static String lyDo(LocalDate ngay, String gio, int lead) {
        return NgayGiao.lyDoKhongChon(ngay, HOM_NAY.atTime(LocalTime.parse(gio)), DONG, lead);
    }

    @Test
    void homNayChiNhanKhiConItNhatHaiGioTruocGioDong() {
        assertNull(lyDo(HOM_NAY, "18:59", 0));
        assertNull(lyDo(HOM_NAY, "19:00", 0), "đúng 2 giờ trước giờ đóng vẫn nhận");
        assertEquals(NgayGiao.QUA_GIO_HOM_NAY, lyDo(HOM_NAY, "19:01", 0));
        assertEquals(NgayGiao.QUA_GIO_HOM_NAY, lyDo(HOM_NAY, "23:30", 0), "không quay vòng qua nửa đêm");
        assertNull(lyDo(HOM_NAY.plusDays(1), "23:30", 0), "ngày mai không bị mốc giờ chặn");
    }

    @Test
    void ngaySomNhatTheoSoNgayChuanBiCuaVung() {
        assertEquals(NgayGiao.CHUA_DU_NGAY_CHUAN_BI, lyDo(HOM_NAY, "08:00", 1));
        assertNull(lyDo(HOM_NAY.plusDays(1), "08:00", 1));
        assertEquals(NgayGiao.CHUA_DU_NGAY_CHUAN_BI, lyDo(HOM_NAY.plusDays(2), "08:00", 3));
    }

    @Test
    void chiTuHomNayToiBayNgayToi() {
        assertNull(lyDo(HOM_NAY.plusDays(7), "08:00", 0));
        assertEquals(NgayGiao.NGOAI_KHOANG, lyDo(HOM_NAY.plusDays(8), "08:00", 0));
        assertEquals(NgayGiao.NGOAI_KHOANG, lyDo(HOM_NAY.minusDays(1), "08:00", 0));
        assertEquals(8, NgayGiao.cacNgay(HOM_NAY).size());
        assertEquals(HOM_NAY.plusDays(7), NgayGiao.cacNgay(HOM_NAY).get(7));
    }

    @Test
    void vungChuanBiQuaBayNgayThiKhongNgayNaoChonDuoc() {
        for (LocalDate d : NgayGiao.cacNgay(HOM_NAY)) {
            assertEquals(NgayGiao.CHUA_DU_NGAY_CHUAN_BI, NgayGiao.lyDoKhongChon(d, LocalDateTime.of(HOM_NAY, LocalTime.NOON), DONG, 8));
        }
    }
}

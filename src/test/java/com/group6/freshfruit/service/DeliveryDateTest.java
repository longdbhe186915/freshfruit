package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/** Ngày giao: số ngày chuẩn bị của vùng, mốc 2 giờ trước giờ đóng cửa, tối đa +7 ngày. */
class DeliveryDateTest {

    private static final LocalDate HOM_NAY = LocalDate.of(2026, 12, 15);
    private static final LocalTime DONG = LocalTime.of(21, 0);

    private static String lyDo(LocalDate ngay, String gio, int lead) {
        return DeliveryDate.lyDoKhongChon(ngay, HOM_NAY.atTime(LocalTime.parse(gio)), DONG, lead);
    }

    @Test
    void homNayChiNhanKhiConItNhatHaiGioTruocGioDong() {
        assertNull(lyDo(HOM_NAY, "18:59", 0));
        assertNull(lyDo(HOM_NAY, "19:00", 0), "đúng 2 giờ trước giờ đóng vẫn nhận");
        assertEquals(DeliveryDate.QUA_GIO_HOM_NAY, lyDo(HOM_NAY, "19:01", 0));
        assertEquals(DeliveryDate.QUA_GIO_HOM_NAY, lyDo(HOM_NAY, "23:30", 0), "không quay vòng qua nửa đêm");
        assertNull(lyDo(HOM_NAY.plusDays(1), "23:30", 0), "ngày mai không bị mốc giờ chặn");
    }

    @Test
    void caNgayTinhHanGiaoHomNayTheoCuoiNgayVanDatDuocChoNgayMai() {
        var midnight = LocalTime.MIDNIGHT;
        assertNull(DeliveryDate.lyDoKhongChon(HOM_NAY, HOM_NAY.atStartOfDay(), midnight, 0));
        assertNull(DeliveryDate.lyDoKhongChon(HOM_NAY, HOM_NAY.atTime(21, 1), midnight, 0));
        assertNull(DeliveryDate.lyDoKhongChon(HOM_NAY, HOM_NAY.atTime(22, 0), midnight, 0));
        assertEquals(DeliveryDate.QUA_GIO_HOM_NAY,
                DeliveryDate.lyDoKhongChon(HOM_NAY, HOM_NAY.atTime(22, 1), midnight, 0));
        assertNull(DeliveryDate.lyDoKhongChon(HOM_NAY.plusDays(1), HOM_NAY.atTime(23, 59), midnight, 0));
        assertEquals(DeliveryDate.CHUA_DU_NGAY_CHUAN_BI,
                DeliveryDate.lyDoKhongChon(HOM_NAY, HOM_NAY.atTime(8, 0), midnight, 1));
    }

    @Test
    void ngaySomNhatTheoSoNgayChuanBiCuaVung() {
        assertEquals(DeliveryDate.CHUA_DU_NGAY_CHUAN_BI, lyDo(HOM_NAY, "08:00", 1));
        assertNull(lyDo(HOM_NAY.plusDays(1), "08:00", 1));
        assertEquals(DeliveryDate.CHUA_DU_NGAY_CHUAN_BI, lyDo(HOM_NAY.plusDays(2), "08:00", 3));
    }

    @Test
    void chiTuHomNayToiBayNgayToi() {
        assertNull(lyDo(HOM_NAY.plusDays(7), "08:00", 0));
        assertEquals(DeliveryDate.NGOAI_KHOANG, lyDo(HOM_NAY.plusDays(8), "08:00", 0));
        assertEquals(DeliveryDate.NGOAI_KHOANG, lyDo(HOM_NAY.minusDays(1), "08:00", 0));
        assertEquals(8, DeliveryDate.cacNgay(HOM_NAY).size());
        assertEquals(HOM_NAY.plusDays(7), DeliveryDate.cacNgay(HOM_NAY).get(7));
    }

    @Test
    void vungChuanBiQuaBayNgayThiKhongNgayNaoChonDuoc() {
        for (LocalDate d : DeliveryDate.cacNgay(HOM_NAY)) {
            assertEquals(DeliveryDate.CHUA_DU_NGAY_CHUAN_BI, DeliveryDate.lyDoKhongChon(d, LocalDateTime.of(HOM_NAY, LocalTime.NOON), DONG, 8));
        }
    }
}

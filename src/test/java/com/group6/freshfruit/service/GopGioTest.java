package com.group6.freshfruit.service;

import static com.group6.freshfruit.service.GopGio.QuyetDinh.CHUYEN_HET;
import static com.group6.freshfruit.service.GopGio.QuyetDinh.GOP_VA_THANH_TOAN;
import static com.group6.freshfruit.service.GopGio.QuyetDinh.HOI;
import static com.group6.freshfruit.service.GopGio.QuyetDinh.KHONG_LAM_GI;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.group6.freshfruit.service.GopGio.Dong;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Gộp giỏ: cộng dòng trùng tối đa 99, thêm dòng mới; quyết định sau đăng nhập theo SPEC 2.2. */
class GopGioTest {

    private static Dong sku(long id, int sl, long gia) {
        return new Dong(id, null, sl, BigDecimal.valueOf(gia));
    }

    private static Dong combo(long id, int sl, long gia) {
        return new Dong(null, id, sl, BigDecimal.valueOf(gia));
    }

    @Test
    void congDongTrungGiuGiaTaiKhoanThemDongMoi() {
        var kq = GopGio.gop(List.of(sku(1, 2, 10000), combo(5, 1, 90000)), List.of(sku(1, 3, 12000), sku(2, 1, 20000)));
        assertEquals(List.of(sku(1, 5, 10000), combo(5, 1, 90000), sku(2, 1, 20000)), kq);
    }

    @Test
    void toiDa99() {
        assertEquals(List.of(sku(1, 99, 10000)), GopGio.gop(List.of(sku(1, 60, 10000)), List.of(sku(1, 50, 10000))));
        assertEquals(List.of(combo(5, 99, 1)), GopGio.gop(List.of(combo(5, 99, 1)), List.of(combo(5, 1, 1))));
    }

    @Test
    void bienTheVaComboCungSoIdKhongBiGop() {
        var kq = GopGio.gop(List.of(sku(7, 1, 1)), List.of(combo(7, 1, 1)));
        assertEquals(List.of(sku(7, 1, 1), combo(7, 1, 1)), kq);
    }

    @Test
    void gioTaiKhoanRongThiLaGioTam() {
        assertEquals(List.of(sku(1, 3, 12000)), GopGio.gop(List.of(), List.of(sku(1, 3, 12000))));
    }

    @Test
    void quyetDinhSauDangNhap() {
        assertEquals(KHONG_LAM_GI, GopGio.quyetDinh(false, true, true));
        assertEquals(KHONG_LAM_GI, GopGio.quyetDinh(false, false, false));
        assertEquals(CHUYEN_HET, GopGio.quyetDinh(true, false, false));
        assertEquals(CHUYEN_HET, GopGio.quyetDinh(true, false, true));
        assertEquals(GOP_VA_THANH_TOAN, GopGio.quyetDinh(true, true, true));
        assertEquals(HOI, GopGio.quyetDinh(true, true, false));
    }
}

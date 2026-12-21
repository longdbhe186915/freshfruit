package com.group6.freshfruit.service.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.reward.PointConfigRepository;
import com.group6.freshfruit.repository.reward.RewardPointRepository;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** Điểm thưởng: trần %, đổi điểm ra tiền, hoàn điểm idempotent, tích điểm idempotent. */
@ExtendWith(MockitoExtension.class)
class RewardPointServiceTest {

    private static final PointConfigRepository.QuyTacDiem RULE =
            new PointConfigRepository.QuyTacDiem(10000, 1000, 20);

    @Mock RewardPointRepository soDiem;
    @Mock PointConfigRepository cauHinh;
    @Mock UserRepository people;
    @Mock OrderRepository orders;
    @InjectMocks RewardPointService service;

    @BeforeEach
    void setUp() {
        // shopId() được gọi trước khi đọc cấu hình.
        org.mockito.Mockito.lenient().when(people.shopId()).thenReturn(1L);
        org.mockito.Mockito.lenient().when(cauHinh.doc(1L)).thenReturn(RULE);
    }

    @Test
    void tranDiemTheoPhanTramGiaTriHang() {
        // 200.000 × 20% = 40.000 đ => 40 điểm ở 1.000 đ/điểm.
        assertEquals(40, service.tranDiemToiDa(RULE, new BigDecimal("200000")));
        assertEquals(0, service.tranDiemToiDa(RULE, BigDecimal.ZERO));
        assertEquals(0, service.tranDiemToiDa(RULE, null));
    }

    @Test
    void doiDiemRaTienTheoVndMoiDiem() {
        when(soDiem.soDu(1)).thenReturn(100);
        var kq = service.tinhDiem(1, new BigDecimal("200000"), 30);
        assertEquals(30, kq.diemSuDung());
        assertEquals(0, BigDecimal.valueOf(30000).compareTo(kq.tienGiam()));
        assertEquals(20, kq.tranPhanTram());
    }

    @Test
    void dungQuaSoDuTraBadRequest() {
        when(soDiem.soDu(1)).thenReturn(10);
        var error = assertThrows(ApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), 11));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void dungQuaTranTraBadRequest() {
        when(soDiem.soDu(1)).thenReturn(1000);
        // Trần 40 điểm cho đơn 200.000; xin 41 là sai.
        var error = assertThrows(ApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), 41));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void soAmTraBadRequest() {
        var error = assertThrows(ApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), -1));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void soDuAmKhongChoDungDiemNhungVanChoTinhTamKhongDungDiem() {
        when(soDiem.soDu(1)).thenReturn(-15);

        assertEquals(0, service.tinhDiem(1, new BigDecimal("200000"), 0).diemKhaDung());
        var error = assertThrows(ApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), 1));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void tichDiemTinhTrenTienHangThucTra() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(orders.netPaidTotal(7)).thenReturn(new BigDecimal("255000"));
        when(soDiem.daCoChoDon(7, "earn")).thenReturn(false);
        assertEquals(25, service.tichDiemChoDon(7), "255.000 / 10.000 = 25 điểm, không tính phí ship");
        verify(soDiem).ghi(3, 7L, "earn", 25);
    }

    @Test
    void tichDiemApDungHeSoHangTruocKhiLamTron() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(orders.netPaidTotal(7)).thenReturn(new BigDecimal("1000000"));
        when(soDiem.daCoChoDon(7, "earn")).thenReturn(false);
        when(soDiem.diemXetHang(3)).thenReturn(500L);

        assertEquals(120, service.tichDiemChoDon(7));

        InOrder order = inOrder(soDiem);
        order.verify(soDiem).khoaNguoiDungChoGhi(3);
        order.verify(soDiem).daCoChoDon(7, "earn");
        order.verify(soDiem).diemXetHang(3);
        order.verify(soDiem).ghi(3, 7L, "earn", 120);
    }

    @Test
    void lamTronDiemXuongSauKhiNhanHeSo() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(orders.netPaidTotal(7)).thenReturn(new BigDecimal("19999"));
        when(soDiem.daCoChoDon(7, "earn")).thenReturn(false);
        when(soDiem.diemXetHang(3)).thenReturn(500L);

        assertEquals(2, service.tichDiemChoDon(7));

        verify(soDiem).ghi(3, 7L, "earn", 2);
    }

    @Test
    void tomTatHienThiHangTheoTongDiemEarnTronDoi() {
        when(soDiem.tongHop(3)).thenReturn(Map.of("da_tich", 2000, "da_dung", 0));
        when(soDiem.soDu(3)).thenReturn(2100);
        when(soDiem.diemXetHang(3)).thenReturn(2000L);

        var summary = service.tomTat(3);

        assertEquals(2000L, summary.get("diemXetHang"));
        assertEquals(Map.of("ma", "diamond", "ten", "Kim Cương", "heSo", new BigDecimal("2.0")),
                summary.get("hangThanhVien"));
    }

    @Test
    void hangThanhVienDungNguongDangCauHinh() {
        when(soDiem.diemXetHang(3)).thenReturn(0L, 499L, 500L, 999L, 1000L, 1999L, 2000L);

        assertEquals("member", service.hangThanhVien(3));
        assertEquals("member", service.hangThanhVien(3));
        assertEquals("silver", service.hangThanhVien(3));
        assertEquals("silver", service.hangThanhVien(3));
        assertEquals("gold", service.hangThanhVien(3));
        assertEquals("gold", service.hangThanhVien(3));
        assertEquals("diamond", service.hangThanhVien(3));
    }

    @Test
    void tichDiemHaiLanChiCongMotLan() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(soDiem.daCoChoDon(7, "earn")).thenReturn(true);
        assertEquals(0, service.tichDiemChoDon(7));
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void khongTichDiemNeuDaHoanTienXong() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(orders.hasCompletedRefund(7)).thenReturn(true);

        assertEquals(0, service.tichDiemChoDon(7));

        verify(soDiem).khoaNguoiDungChoGhi(3);
        verify(soDiem, never()).daCoChoDon(7, "earn");
        verify(orders, never()).netPaidTotal(7);
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void hoanDiemDungBangSoDaTru() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(soDiem.daCoChoDon(7, "refund_on_cancel")).thenReturn(false);
        when(soDiem.diemDaTruCuaDon(7)).thenReturn(30);
        service.hoanDiemKhiHuy(7);
        verify(soDiem).ghi(3, 7L, "refund_on_cancel", 30);
    }

    @Test
    void hoanDiemHaiLanChiGhiMotLan() {
        when(soDiem.daCoChoDon(7, "refund_on_cancel")).thenReturn(true);
        service.hoanDiemKhiHuy(7);
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void donKhongDungDiemThiKhongHoan() {
        when(soDiem.daCoChoDon(7, "refund_on_cancel")).thenReturn(false);
        when(soDiem.diemDaTruCuaDon(7)).thenReturn(0);
        service.hoanDiemKhiHuy(7);
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void hoanHangThuHoiToanBoEarnBangGiaoDichDieuChinhAm() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(false);
        when(soDiem.diemEarnCuaDon(7)).thenReturn(25);

        assertEquals(25, service.thuHoiDiemKhiHoanTat(7));

        verify(soDiem).khoaNguoiDungChoGhi(3);
        verify(soDiem).ghi(3, 7L, "adjust", -25);
    }

    @Test
    void hoanHangLapLaiKhongThuHoiHaiLan() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(true);

        assertEquals(0, service.thuHoiDiemKhiHoanTat(7));
        verify(soDiem, never()).diemEarnCuaDon(7);
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void khongThuHoiNeuDonChuaDuocTichEarn() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(false);
        when(soDiem.diemEarnCuaDon(7)).thenReturn(0);

        assertEquals(0, service.thuHoiDiemKhiHoanTat(7));
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void giaoThatBaiTraLaiDiemDaDung() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(
                Map.of("id", 7L, "user_id", 3L, "trang_thai", "delivery_failed", "thanh_toan", "unpaid")));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(false);
        when(soDiem.diemEarnCuaDon(7)).thenReturn(0);
        when(soDiem.daCoChoDon(7, "refund_on_cancel")).thenReturn(false);
        when(soDiem.diemDaTruCuaDon(7)).thenReturn(200);

        assertEquals(0, service.thuHoiDiemKhiHoanTat(7));
        verify(soDiem).ghi(3, 7L, "refund_on_cancel", 200);
        verify(soDiem, never()).ghi(3, 7L, "adjust", 0);
    }

    @Test
    void hoanToanBoTienVuaThuHoiEarnVuaTraDiemDaDung() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(
                Map.of("id", 7L, "user_id", 3L, "trang_thai", "completed", "thanh_toan", "refunded_outside")));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(false);
        when(soDiem.diemEarnCuaDon(7)).thenReturn(25);
        when(soDiem.daCoChoDon(7, "refund_on_cancel")).thenReturn(false);
        when(soDiem.diemDaTruCuaDon(7)).thenReturn(40);

        assertEquals(25, service.thuHoiDiemKhiHoanTat(7));
        verify(soDiem).ghi(3, 7L, "adjust", -25);
        verify(soDiem).ghi(3, 7L, "refund_on_cancel", 40);
    }

    @Test
    void hoanMotPhanChiThuHoiEarnKhongTraDiemDaDung() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(
                Map.of("id", 7L, "user_id", 3L, "trang_thai", "completed", "thanh_toan", "paid")));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(false);
        when(soDiem.diemEarnCuaDon(7)).thenReturn(25);

        assertEquals(25, service.thuHoiDiemKhiHoanTat(7));
        verify(soDiem).ghi(3, 7L, "adjust", -25);
        verify(soDiem, never()).diemDaTruCuaDon(7);
    }

    @Test
    void hoanToanBoLapLaiKhongGhiTrung() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(
                Map.of("id", 7L, "user_id", 3L, "trang_thai", "completed", "thanh_toan", "refunded_outside")));
        when(soDiem.daCoChoDon(7, "adjust")).thenReturn(true);
        when(soDiem.daCoChoDon(7, "refund_on_cancel")).thenReturn(true);

        assertEquals(0, service.thuHoiDiemKhiHoanTat(7));
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void dieuChinhCongDiemChoKhachDangAm() {
        when(soDiem.khoaKhachHoatDong(3)).thenReturn(true);
        when(soDiem.soDu(3)).thenReturn(-50);

        assertEquals(-30, service.dieuChinhDiem(3, 20));
        verify(soDiem).ghi(3, null, "adjust", 20);
    }

    @Test
    void truDiemKhiDatKiemSoDuTrongTransaction() {
        when(soDiem.soDu(3)).thenReturn(5);
        var error = assertThrows(ApiException.class, () -> service.truDiemKhiDat(3, 7, 6));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(soDiem, never()).ghi(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void dieuChinhCongDiemKhoaSoDuTruocKhiGhi() {
        when(soDiem.khoaKhachHoatDong(3)).thenReturn(true);
        when(soDiem.soDu(3)).thenReturn(10);

        assertEquals(15, service.dieuChinhDiem(3, 5));

        InOrder order = inOrder(soDiem);
        order.verify(soDiem).khoaKhachHoatDong(3);
        order.verify(soDiem).soDu(3);
        order.verify(soDiem).ghi(3, null, "adjust", 5);
    }

    @Test
    void dieuChinhTruDiemKhongChoSoDuAm() {
        when(soDiem.khoaKhachHoatDong(3)).thenReturn(true);
        when(soDiem.soDu(3)).thenReturn(10);

        var error = assertThrows(ApiException.class, () -> service.dieuChinhDiem(3, -11));

        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(soDiem, never()).ghi(anyLong(), isNull(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void dieuChinhTruDiemHopLeGhiSoAm() {
        when(soDiem.khoaKhachHoatDong(3)).thenReturn(true);
        when(soDiem.soDu(3)).thenReturn(10);

        assertEquals(6, service.dieuChinhDiem(3, -4));

        verify(soDiem).ghi(3, null, "adjust", -4);
    }

    @Test
    void dieuChinhKhongChapNhanKhachKhongHoatDongHoacSoKhong() {
        var inactive = assertThrows(ApiException.class, () -> service.dieuChinhDiem(3, 1));
        var zero = assertThrows(ApiException.class, () -> service.dieuChinhDiem(3, 0));

        assertEquals(HttpStatus.NOT_FOUND, inactive.status());
        assertEquals(HttpStatus.BAD_REQUEST, zero.status());
        verify(soDiem, never()).ghi(anyLong(), isNull(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void dieuChinhKhongChoVuotGioiHanSoDu() {
        when(soDiem.khoaKhachHoatDong(3)).thenReturn(true);
        when(soDiem.soDu(3)).thenReturn(Integer.MAX_VALUE);

        var error = assertThrows(ApiException.class, () -> service.dieuChinhDiem(3, 1));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(soDiem, never()).ghi(anyLong(), isNull(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void danhSachDiemPhanTrangTheoTrangVaTimKiem() {
        when(soDiem.khachHang("nga", 10, 10)).thenReturn(java.util.List.of());
        when(soDiem.demKhachHang("nga")).thenReturn(21L);

        var result = service.khachHang(" nga ", 2, 10);

        assertEquals(21, result.tong());
        assertEquals(2, result.trang());
        assertEquals(10, result.kichThuoc());
        verify(soDiem).khachHang("nga", 10, 10);
        verify(soDiem).demKhachHang("nga");
    }

    @Test
    void danhSachDiemGioiHanKichThuocTrang() {
        when(soDiem.khachHang(null, 100, 0)).thenReturn(java.util.List.of());
        when(soDiem.demKhachHang(null)).thenReturn(0L);

        var result = service.khachHang(null, 0, 999);

        assertEquals(1, result.trang());
        assertEquals(100, result.kichThuoc());
        verify(soDiem).khachHang(null, 100, 0);
    }
}

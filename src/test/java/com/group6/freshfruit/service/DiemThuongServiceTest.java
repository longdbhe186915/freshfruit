package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.CauHinhDiemRepository;
import com.group6.freshfruit.repository.DiemThuongRepository;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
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
class DiemThuongServiceTest {

    private static final CauHinhDiemRepository.QuyTacDiem RULE =
            new CauHinhDiemRepository.QuyTacDiem(10000, 1000, 20);

    @Mock DiemThuongRepository soDiem;
    @Mock CauHinhDiemRepository cauHinh;
    @Mock NguoiDungRepository people;
    @Mock DonHangRepository orders;
    @InjectMocks DiemThuongService service;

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
        var error = assertThrows(LoiApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), 11));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void dungQuaTranTraBadRequest() {
        when(soDiem.soDu(1)).thenReturn(1000);
        // Trần 40 điểm cho đơn 200.000; xin 41 là sai.
        var error = assertThrows(LoiApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), 41));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void soAmTraBadRequest() {
        var error = assertThrows(LoiApiException.class, () -> service.tinhDiem(1, new BigDecimal("200000"), -1));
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
    void tichDiemHaiLanChiCongMotLan() {
        when(orders.find(7)).thenReturn(java.util.Optional.of(Map.of("id", 7L, "user_id", 3L)));
        when(soDiem.daCoChoDon(7, "earn")).thenReturn(true);
        assertEquals(0, service.tichDiemChoDon(7));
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
    void truDiemKhiDatKiemSoDuTrongTransaction() {
        when(soDiem.soDu(3)).thenReturn(5);
        var error = assertThrows(LoiApiException.class, () -> service.truDiemKhiDat(3, 7, 6));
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

        var error = assertThrows(LoiApiException.class, () -> service.dieuChinhDiem(3, -11));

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
        var inactive = assertThrows(LoiApiException.class, () -> service.dieuChinhDiem(3, 1));
        var zero = assertThrows(LoiApiException.class, () -> service.dieuChinhDiem(3, 0));

        assertEquals(HttpStatus.NOT_FOUND, inactive.status());
        assertEquals(HttpStatus.BAD_REQUEST, zero.status());
        verify(soDiem, never()).ghi(anyLong(), isNull(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void dieuChinhKhongChoVuotGioiHanSoDu() {
        when(soDiem.khoaKhachHoatDong(3)).thenReturn(true);
        when(soDiem.soDu(3)).thenReturn(Integer.MAX_VALUE);

        var error = assertThrows(LoiApiException.class, () -> service.dieuChinhDiem(3, 1));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(soDiem, never()).ghi(anyLong(), isNull(), org.mockito.ArgumentMatchers.anyString(), anyInt());
    }
}

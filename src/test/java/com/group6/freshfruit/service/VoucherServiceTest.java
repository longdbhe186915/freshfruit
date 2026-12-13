package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.VoucherRepository;
import com.group6.freshfruit.repository.VoucherRepository.VoucherApDung;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** Điều kiện voucher: hết lượt, đơn tối thiểu, voucher riêng sai người, không chọn voucher. */
@ExtendWith(MockitoExtension.class)
class VoucherServiceTest {

    private static final BigDecimal TIEN_HANG = new BigDecimal("200000");

    @Mock VoucherRepository vouchers;
    @Mock NguoiDungRepository people;
    @InjectMocks VoucherService service;

    private static VoucherApDung voucher(String loai, String giaTri, String tran, String toiThieu,
            Long nguoiNhan, int tong, int daDung) {
        return new VoucherApDung(5, "FRUIT20", loai, new BigDecimal(giaTri),
                tran == null ? null : new BigDecimal(tran), new BigDecimal(toiThieu), nguoiNhan, tong, daDung, 1, 0);
    }

    private static VoucherApDung voucher(String loai, String giaTri, String tran, String toiThieu,
            Long nguoiNhan, int tong, int daDung, int gioiHanKhach, int daDungCuaKhach) {
        return new VoucherApDung(5, "FRUIT20", loai, new BigDecimal(giaTri),
                tran == null ? null : new BigDecimal(tran), new BigDecimal(toiThieu), nguoiNhan, tong, daDung,
                gioiHanKhach, daDungCuaKhach);
    }

    @Test
    void khongChonVoucherThiTraNull() {
        assertNull(service.kiemTra(1, null, TIEN_HANG));
        verify(vouchers, never()).apDungDuoc(anyLong(), anyLong());
    }

    @Test
    void giamPhanTramBiChanTran() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("percent", "20", "30000", "0", null, 10, 0)));
        var v = service.kiemTra(1, 5L, TIEN_HANG);
        // 200.000 × 20% = 40.000 nên chỉ còn 30.000 theo trần.
        assertEquals(0, BigDecimal.valueOf(30000).compareTo(v.tienGiam()));
    }

    @Test
    void giamCoDinhKhongVuotTienHang() {
        var v = voucher("fixed", "500000", null, "0", null, 10, 0);
        assertEquals(0, TIEN_HANG.compareTo(service.tienGiam(v, TIEN_HANG)));
    }

    @Test
    void hetLuotTraConflict() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("fixed", "20000", null, "0", null, 2, 2)));
        var error = assertThrows(LoiApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void khachDaDungDuVoucherVuotGioiHanTraConflict() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", null, 10, 4, 2, 2)));
        var error = assertThrows(LoiApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));
        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("voucher_id", error.field());
    }

    @Test
    void khachDuocDungDenNguongDaCauHinh() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", null, 10, 4, 2, 1)));
        service.kiemTra(1, 5L, TIEN_HANG);
    }

    @Test
    void khoaVoucherKhiDatHang() {
        service.khoaChoDatHang(5);
        verify(vouchers).lockForUse(5);
    }

    @Test
    void duoiDonToiThieuTraBadRequest() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("fixed", "20000", null, "300000", null, 5, 0)));
        var error = assertThrows(LoiApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void voucherKhongTonTaiHoacSaiNguoiTraBadRequest() {
        when(vouchers.apDungDuoc(9, 1)).thenReturn(Optional.empty());
        var error = assertThrows(LoiApiException.class, () -> service.kiemTra(1, 9L, TIEN_HANG));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void luuVoucherHetLuotTraConflict() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("fixed", "20000", null, "0", null, 1, 1)));
        var error = assertThrows(LoiApiException.class, () -> service.luu(1, 5));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(vouchers, never()).luu(anyLong(), anyLong());
    }

    @Test
    void luuVoucherThanhCong() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("fixed", "20000", null, "0", null, 3, 0)));
        service.luu(1, 5);
        verify(vouchers).luu(1, 5);
    }

    @Test
    void setVoucherChoKetQuaDung() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("percent", "20", "30000", "0", null, 10, 0)));
        var v = service.kiemTra(1, 5L, TIEN_HANG);
        assertEquals(5, v.voucher().id());
        assertEquals(0, BigDecimal.valueOf(30000).compareTo(v.tienGiam()));
    }
}

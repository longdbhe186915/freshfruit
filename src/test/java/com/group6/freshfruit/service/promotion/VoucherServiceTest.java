package com.group6.freshfruit.service.promotion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository.VoucherApDung;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import com.group6.freshfruit.service.reward.RewardPointService;

/** Điều kiện voucher: hết lượt, đơn tối thiểu, voucher riêng sai người, không chọn voucher. */
@ExtendWith(MockitoExtension.class)
class VoucherServiceTest {

    private static final BigDecimal TIEN_HANG = new BigDecimal("200000");

    @Mock VoucherRepository vouchers;
    @Mock UserRepository people;
    @Mock RewardPointService points;
    @InjectMocks VoucherService service;

    private static VoucherApDung voucher(String loai, String giaTri, String tran, String toiThieu,
            Long nguoiNhan, int tong, int daDung) {
        return new VoucherApDung(5, "FRUIT20", loai, new BigDecimal(giaTri),
                tran == null ? null : new BigDecimal(tran), new BigDecimal(toiThieu), nguoiNhan, tong, daDung,
                1, 0, List.of(), false);
    }

    private static VoucherApDung voucher(String loai, String giaTri, String tran, String toiThieu,
            Long nguoiNhan, int tong, int daDung, int gioiHanKhach, int daDungCuaKhach) {
        return new VoucherApDung(5, "FRUIT20", loai, new BigDecimal(giaTri),
                tran == null ? null : new BigDecimal(tran), new BigDecimal(toiThieu), nguoiNhan, tong, daDung,
                gioiHanKhach, daDungCuaKhach, List.of(), false);
    }

    private static VoucherApDung voucher(String loai, String giaTri, String tran, String toiThieu,
            Long nguoiNhan, int tong, int daDung, List<String> hangDuocDung, boolean voucherBoiThuong) {
        return new VoucherApDung(5, "FRUIT20", loai, new BigDecimal(giaTri),
                tran == null ? null : new BigDecimal(tran), new BigDecimal(toiThieu), nguoiNhan, tong, daDung,
                1, 0, hangDuocDung, voucherBoiThuong);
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
        var error = assertThrows(ApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void khachDaDungDuVoucherVuotGioiHanTraConflict() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", null, 10, 4, 2, 2)));
        var error = assertThrows(ApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));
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
        var error = assertThrows(ApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void voucherKhongTonTaiHoacSaiNguoiTraBadRequest() {
        when(vouchers.apDungDuoc(9, 1)).thenReturn(Optional.empty());
        var error = assertThrows(ApiException.class, () -> service.kiemTra(1, 9L, TIEN_HANG));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
    }

    @Test
    void luuVoucherHetLuotTraConflict() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("fixed", "20000", null, "0", null, 1, 1)));
        var error = assertThrows(ApiException.class, () -> service.luu(1, 5));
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
    void khongLuuVoucherKhongDanhChoHangHienTai() {
        when(points.hangThanhVien(1)).thenReturn("member");
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", null, 3, 0, List.of("gold"), false)));

        var error = assertThrows(ApiException.class, () -> service.luu(1, 5));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("voucher_id", error.field());
        verify(vouchers, never()).luu(1, 5);
    }

    @Test
    void danhSachCongKhaiChiHienVoucherDanhChoHang() {
        when(points.hangThanhVien(1)).thenReturn("silver");
        when(vouchers.congKhai(1L)).thenReturn(List.of(
                Map.of("id", 1L, "hang_duoc_dung", List.of("silver"), "voucher_boi_thuong", false),
                Map.of("id", 2L, "hang_duoc_dung", List.of("gold"), "voucher_boi_thuong", false)));

        var result = service.dangPhat(1);

        assertEquals(List.of(1L), result.stream().map(v -> v.get("id")).toList());
    }

    @Test
    void guestChiXemVoucherApDungMoiHang() {
        when(vouchers.congKhai(null)).thenReturn(List.of(
                Map.of("id", 1L, "hang_duoc_dung", List.of(), "voucher_boi_thuong", false),
                Map.of("id", 2L, "hang_duoc_dung", List.of("member", "silver", "gold", "diamond"),
                        "voucher_boi_thuong", false),
                Map.of("id", 3L, "hang_duoc_dung", List.of("silver"), "voucher_boi_thuong", false)));

        var result = service.dangPhatCongKhai();

        assertEquals(List.of(1L, 2L), result.stream().map(v -> v.get("id")).toList());
    }

    @Test
    void khoAnVoucherKhongDanhChoHangHienTai() {
        when(points.hangThanhVien(1)).thenReturn("silver");
        when(vouchers.khoCuaKhach(1)).thenReturn(List.of(
                Map.of("id", 1L, "hang_duoc_dung", List.of("silver"), "voucher_boi_thuong", false),
                Map.of("id", 2L, "hang_duoc_dung", List.of("gold"), "voucher_boi_thuong", false)));

        var result = service.kho(1);

        assertEquals(List.of(1L), result.stream().map(v -> v.get("id")).toList());
    }

    @Test
    void khoHienVoucherCongKhaiChuaLuuVaKhongLapVoucherDaLuu() {
        when(points.hangThanhVien(1)).thenReturn("silver");
        when(vouchers.congKhai(1L)).thenReturn(List.<Map<String, Object>>of(
                Map.of("id", 1L, "hang_duoc_dung", List.of("silver"), "voucher_boi_thuong", false),
                Map.<String, Object>of("id", 2L, "hang_duoc_dung", List.of("silver"), "voucher_boi_thuong", false,
                        "da_luu", 0)));
        when(vouchers.khoCuaKhach(1)).thenReturn(List.<Map<String, Object>>of(
                Map.<String, Object>of("id", 2L, "hang_duoc_dung", List.of("silver"), "voucher_boi_thuong", false,
                        "da_luu", 1, "voucher_rieng", 0),
                Map.of("id", 3L, "hang_duoc_dung", List.of("gold"), "voucher_boi_thuong", true)));

        var result = service.kho(1);

        assertEquals(List.of(1L, 2L, 3L), result.stream().map(v -> v.get("id")).toList());
        assertEquals(1, ((Number) result.get(1).get("da_luu")).intValue());
        assertEquals(0, ((Number) result.get(1).get("voucher_rieng")).intValue());
    }

    @Test
    void checkoutTuChoiVoucherSaiHang() {
        when(points.hangThanhVien(1)).thenReturn("member");
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", null, 3, 0, List.of("gold"), false)));

        var error = assertThrows(ApiException.class, () -> service.kiemTra(1, 5L, TIEN_HANG));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("voucher_id", error.field());
    }

    @Test
    void voucherBoiThuongBoQuaHangNhungVanKiemTraNguoiNhan() {
        when(vouchers.apDungDuoc(5, 3)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", 3L, 1, 0, List.of("diamond"), true)));

        service.kiemTra(3, 5L, TIEN_HANG);

        verify(points, never()).hangThanhVien(3);
    }

    @Test
    void voucherBoiThuongChiDanhChoNguoiNhan() {
        when(vouchers.apDungDuoc(5, 3)).thenReturn(Optional.of(
                voucher("fixed", "20000", null, "0", 4L, 1, 0, List.of(), true)));

        var error = assertThrows(ApiException.class, () -> service.kiemTra(3, 5L, TIEN_HANG));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("voucher_id", error.field());
    }

    @Test
    void setVoucherChoKetQuaDung() {
        when(vouchers.apDungDuoc(5, 1)).thenReturn(Optional.of(voucher("percent", "20", "30000", "0", null, 10, 0)));
        var v = service.kiemTra(1, 5L, TIEN_HANG);
        assertEquals(5, v.voucher().id());
        assertEquals(0, BigDecimal.valueOf(30000).compareTo(v.tienGiam()));
    }
}

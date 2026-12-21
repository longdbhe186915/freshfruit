package com.group6.freshfruit.service.promotion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.complaint.GrantCompensationVoucherRequest;
import com.group6.freshfruit.dto.promotion.UpdateVoucherRequest;
import com.group6.freshfruit.dto.promotion.CreateVoucherRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository.VoucherShop;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** Luật voucher phía shop: mã trùng, voucher riêng luôn số lượng 1, không sửa voucher đã kết thúc, bồi thường trùng. */
@ExtendWith(MockitoExtension.class)
class ShopVoucherServiceTest {

    @Mock VoucherRepository vouchers;
    @Mock UserRepository people;
    @InjectMocks ShopVoucherService service;

    private static final LocalDateTime NOW = LocalDateTime.now();

    @BeforeEach
    void setUp() {
        lenient().when(people.shopId()).thenReturn(1L);
    }

    private static VoucherShop shop(String trangThai, LocalDateTime batDau, LocalDateTime ketThuc, int tong, int daDung) {
        return shop(trangThai, batDau, ketThuc, tong, daDung, false);
    }

    private static VoucherShop shop(String trangThai, LocalDateTime batDau, LocalDateTime ketThuc, int tong, int daDung,
            boolean voucherBoiThuong) {
        return new VoucherShop(7, "FRUIT10", "Giảm 10%", "percent", new BigDecimal("10"), new BigDecimal("30000"),
                new BigDecimal("100000"), tong, daDung, 3, null, null, batDau, ketThuc, trangThai,
                List.of(), voucherBoiThuong, 1, null);
    }

    private static CreateVoucherRequest tao(String loai, String giaTri, Long nguoiNhan, String batDau, String ketThuc) {
        return tao(loai, giaTri, nguoiNhan, 1, batDau, ketThuc);
    }

    private static CreateVoucherRequest tao(String loai, String giaTri, Long nguoiNhan, Integer gioiHan,
            String batDau, String ketThuc) {
        return new CreateVoucherRequest("FRUIT10", "Giảm 10%", loai, new BigDecimal(giaTri), null,
                new BigDecimal("100000"), 5, gioiHan, batDau, ketThuc, nguoiNhan, null);
    }

    @Test
    void taoVoucherTrungMaTraConflict() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.of(9L));
        var error = assertThrows(ApiException.class,
                () -> service.create(tao("percent", "10", null, "2026-01-01", "2026-02-01")));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(vouchers, never()).insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(),
                any(), any(), any());
    }

    @Test
    void taoVoucherRiengBiEpSoLuong1() {
        when(vouchers.nguoiNhanHoatDong(5)).thenReturn(Optional.of("Khách A"));
        when(vouchers.insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(11L);
        long id = service.create(tao("percent", "10", 5L, "2030-01-01", "2030-02-01"));
        assertEquals(11, id);
        // Tham số thứ 8 của insert là số lượng: phải là 1 dù form gửi 5.
        // Ngày người dùng nhập là giờ Việt Nam, service đổi sang UTC trước khi ghi (2030-01-01T00:00 VN = 2029-12-31T17:00 UTC).
        verify(vouchers).insert(1L, "FRUIT10", "Giảm 10%", "percent", new BigDecimal("10"), null,
                new BigDecimal("100000"), 1, 5L, LocalDateTime.parse("2029-12-31T17:00"),
                LocalDateTime.parse("2030-01-31T17:00"), "scheduled");
        verify(vouchers).setMaxUsesPerCustomer(1, 11, 1);
    }

    @Test
    void phanTramQua100TraBadRequest() {
        var error = assertThrows(ApiException.class,
                () -> service.create(tao("percent", "101", null, "2026-01-01", "2026-02-01")));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("gia_tri", error.field());
    }

    @Test
    void taoVoucherLuuGioiHanSuDungMoiKhach() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.empty());
        when(vouchers.insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(12L);
        var form = new CreateVoucherRequest("FRUIT10", "Giảm 10%", "percent", new BigDecimal("10"), null,
                BigDecimal.ZERO, 5, 3, "2030-01-01", "2030-02-01", null, null);

        assertEquals(12, service.create(form));
        verify(vouchers).setMaxUsesPerCustomer(1, 12, 3);
    }

    @Test
    void taoVoucherKhongGuiGioiHanMacDinhMot() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.empty());
        when(vouchers.insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(13L);

        assertEquals(13, service.create(tao("fixed", "20000", null, null, "2030-01-01", "2030-02-01")));
        verify(vouchers).setMaxUsesPerCustomer(1, 13, 1);
    }

    @Test
    void taoVoucherLuuHangDuocDungTheoThuTuCoDinh() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.empty());
        when(vouchers.insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(14L);
        var form = new CreateVoucherRequest("FRUIT10", "Giảm 10%", "percent", new BigDecimal("10"), null,
                BigDecimal.ZERO, 5, 1, "2030-01-01", "2030-02-01", null, List.of("gold", "silver"));

        assertEquals(14, service.create(form));
        verify(vouchers).setAllowedTiers(1, 14, List.of("silver", "gold"));
    }

    @Test
    void taoVoucherTuChoiHangLapTruocKhiGhi() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.empty());
        var form = new CreateVoucherRequest("FRUIT10", "Giảm 10%", "percent", new BigDecimal("10"), null,
                BigDecimal.ZERO, 5, 1, "2030-01-01", "2030-02-01", null, List.of("silver", "silver"));

        var error = assertThrows(ApiException.class, () -> service.create(form));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("hang_duoc_dung", error.field());
        verify(vouchers, never()).insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(),
                any(), any(), any());
    }

    @Test
    void gioiHanMoiKhachPhaiDuong() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.empty());
        var form = new CreateVoucherRequest("FRUIT10", "Giảm 10%", "percent", new BigDecimal("10"), null,
                BigDecimal.ZERO, 5, 0, "2030-01-01", "2030-02-01", null, null);

        var error = assertThrows(ApiException.class, () -> service.create(form));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("so_lan_toi_da_moi_khach", error.field());
        verify(vouchers, never()).insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(),
                any(), any(), any());
    }

    @Test
    void hanDungTruocBatDauTraBadRequest() {
        when(vouchers.findIdByCode(1, "FRUIT10")).thenReturn(Optional.empty());
        var error = assertThrows(ApiException.class,
                () -> service.create(tao("fixed", "20000", null, "2026-02-01", "2026-01-01")));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("ket_thuc", error.field());
    }

    @Test
    void suaVoucherDaKetThucTraConflict() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("ended", NOW.minusDays(10), NOW.minusDays(1), 10, 2)));
        var error = assertThrows(ApiException.class,
                () -> service.update(7, new UpdateVoucherRequest("Tên mới", null, null, null, null, null, null)));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(vouchers, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void giamSoLuongDuoiLuotDaDungTraBadRequest() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("active", NOW.minusDays(1), NOW.plusDays(1), 10, 4)));
        var error = assertThrows(ApiException.class,
                () -> service.update(7, new UpdateVoucherRequest(null, 3, null, null, null, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("so_luong", error.field());
    }

    @Test
    void suaVoucherLuuHangMoiVaDanhSachRongXoaGioiHan() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("active", NOW.minusDays(1), NOW.plusDays(1), 10, 4)));
        when(vouchers.update(1, 7, "Giảm 10%", null, null, null, null)).thenReturn(1);

        service.update(7, new UpdateVoucherRequest(null, null, null, null, null, List.of("gold", "silver"), null));
        verify(vouchers).setAllowedTiers(1, 7, List.of("silver", "gold"));

        service.update(7, new UpdateVoucherRequest(null, null, null, null, null, List.of(), null));
        verify(vouchers).setAllowedTiers(1, 7, List.of());
    }

    @Test
    void suaVoucherBoiThuongTuChoiCauHinhHang() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("active", NOW.minusDays(1), NOW.plusDays(1), 10, 0, true)));

        var error = assertThrows(ApiException.class, () -> service.update(7,
                new UpdateVoucherRequest(null, null, null, null, null, List.of("silver"), null)));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("hang_duoc_dung", error.field());
        verify(vouchers, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void khongBatLaiDuocVoucherDaKetThuc() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("ended", NOW.minusDays(5), NOW.minusDays(1), 10, 1)));
        var error = assertThrows(ApiException.class, () -> service.doiTrangThai(7, "active"));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void tamDungVoucherDangHoatDong() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("active", NOW.minusDays(1), NOW.plusDays(1), 10, 1)));
        when(vouchers.doiTrangThai(1, 7, "active", "paused")).thenReturn(1);
        service.doiTrangThai(7, "paused");
        verify(vouchers).doiTrangThai(1, 7, "active", "paused");
    }

    @Test
    void boiThuongCapVoucherLuonVaoKho() {
        var form = new GrantCompensationVoucherRequest(5L, "BUTHUONG01", "Voucher bồi thường", "fixed",
                new BigDecimal("30000"), null, BigDecimal.ZERO, "2026-12-31T00:00", "Khiếu nại đơn DH001");
        when(vouchers.nguoiNhanHoatDong(5)).thenReturn(Optional.of("Khách A"));
        when(vouchers.insert(anyLong(), any(), any(), any(), any(), any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(21L);
        assertEquals(21, service.capBoiThuong(form));
        verify(vouchers).markCompensation(1, 21);
        verify(vouchers).luu(5, 21);
        verify(vouchers).setCompensationReason(1, 21, "Khiếu nại đơn DH001");
    }

    @Test
    void suaVoucherLuuLuotToiDaMoiKhach() {
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(
                shop("active", NOW.minusDays(1), NOW.plusDays(1), 10, 4)));
        when(vouchers.update(1, 7, "Giảm 10%", null, null, null, null)).thenReturn(1);

        service.update(7, new UpdateVoucherRequest(null, null, null, null, null, null, 3));

        verify(vouchers).setMaxUsesPerCustomer(1, 7, 3);
    }

    @Test
    void suaVoucherRiengKhongDoiDuocSoLuong() {
        var rieng = new VoucherShop(7, "RIENG01", "Riêng", "fixed", new BigDecimal("20000"), null, BigDecimal.ZERO,
                1, 0, 1, 5L, "Khách A", NOW.minusDays(1), NOW.plusDays(1), "active", List.of(), false, 1, null);
        when(vouchers.motCuaShop(1, 7)).thenReturn(Optional.of(rieng));

        var error = assertThrows(ApiException.class,
                () -> service.update(7, new UpdateVoucherRequest(null, 2, null, null, null, null, null)));

        assertEquals("so_luong", error.field());
        verify(vouchers, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void boiThuongTrungMaChoCungNguoiTraConflict() {
        var form = new GrantCompensationVoucherRequest(5L, "BUTHUONG01", "Voucher bồi thường", "fixed",
                new BigDecimal("30000"), null, BigDecimal.ZERO, "2026-12-31T00:00", null);
        when(vouchers.daCapCho(1, "BUTHUONG01", 5)).thenReturn(true);
        var error = assertThrows(ApiException.class, () -> service.capBoiThuong(form));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void boiThuongChoKhachDaKhoaTraBadRequest() {
        var form = new GrantCompensationVoucherRequest(5L, "BUTHUONG02", "Voucher bồi thường", "fixed",
                new BigDecimal("30000"), null, BigDecimal.ZERO, "2026-12-31T00:00", null);
        when(vouchers.nguoiNhanHoatDong(5)).thenReturn(Optional.empty());
        var error = assertThrows(ApiException.class, () -> service.capBoiThuong(form));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("nguoi_nhan_id", error.field());
    }

    @Test
    void locTrangThaiTinhTheoGio() {
        when(vouchers.cuaShop(1, null, null)).thenReturn(List.of(
                shop("active", NOW.minusDays(1), NOW.plusDays(1), 10, 1),
                shop("active", NOW.minusDays(5), NOW.minusDays(1), 10, 1),
                shop("scheduled", NOW.plusDays(1), NOW.plusDays(5), 10, 0)));
        var tat = service.list("active", null);
        assertEquals(1, tat.size(), "Voucher active nhưng quá hạn phải bị loại khỏi bộ lọc Đang hoạt động");
        assertEquals(1, service.list("ended", null).size());
        assertEquals(1, service.list("scheduled", null).size());
        assertEquals(3, service.list(null, null).size());
    }
}

package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.ThanhToanRepository;
import com.group6.freshfruit.repository.ThanhToanRepository.GiaoDich;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Tạo link, cổng giả lập báo kết quả và ghi đúng bảng theo từng hành động; khách chỉ chạm đơn của mình. */
class ThanhToanServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 3, 0);
    private static final LocalDateTime HAN = NOW.plusMinutes(20);
    private static final String EMAIL = "khach@x.vn";

    ThanhToanRepository repo;
    DonHangRepository orders;
    ThanhToanService service;
    DonHangService donHang;

    @BeforeEach
    void setUp() {
        repo = mock(ThanhToanRepository.class);
        orders = mock(DonHangRepository.class);
        var people = mock(NguoiDungRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
        // Bean Clock chạy múi VN; service tự đổi sang UTC để so với cột datetime.
        donHang = mock(DonHangService.class);
        service = new ThanhToanService(repo, orders, people, Clock.fixed(NOW.toInstant(ZoneOffset.UTC), com.group6.freshfruit.util.ThoiGian.VN),
                donHang);
    }

    private void don(long userId, String phuongThuc, String trangThai, LocalDateTime han) {
        Map<String, Object> d = new HashMap<>();
        d.put("user_id", userId);
        d.put("phuong_thuc", phuongThuc);
        d.put("trang_thai", trangThai);
        d.put("han", han);
        d.put("tong_tien", new BigDecimal("150000.00"));
        when(repo.khoaDon(5L)).thenReturn(Optional.of(d));
    }

    private static HttpStatus status(Runnable r) {
        return assertThrows(LoiApiException.class, r::run).status();
    }

    // ---------- taoLink ----------

    @Test
    void taoLinkMoiKhiChuaCoGiaoDichConHan() {
        don(7L, "online", "pending_payment", HAN);
        when(repo.giaoDichConHan(5L, NOW)).thenReturn(Optional.empty());
        var link = service.taoLink(5L, EMAIL);
        assertTrue(link.get("url").startsWith("/thanh-toan/gia-lap?ma=TT-"));
        verify(repo).taoGiaoDich(eq(5L), eq(link.get("ma_giao_dich")), eq(new BigDecimal("150000.00")), eq(HAN));
    }

    @Test
    void taoLinkDungLaiGiaoDichConHan() {
        don(7L, "online", "pending_payment", HAN);
        when(repo.giaoDichConHan(5L, NOW)).thenReturn(Optional.of("TT-CU"));
        assertEquals("TT-CU", service.taoLink(5L, EMAIL).get("ma_giao_dich"));
        verify(repo, never()).taoGiaoDich(anyLong(), anyString(), any(), any());
    }

    @Test
    void taoLinkTuChoiDonKhongHopLe() {
        when(repo.khoaDon(5L)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.taoLink(5L, EMAIL)));
        don(8L, "online", "pending_payment", HAN);
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.taoLink(5L, EMAIL)), "đơn người khác");
        don(7L, "cod", "pending_confirm", null);
        assertEquals(HttpStatus.CONFLICT, status(() -> service.taoLink(5L, EMAIL)), "đơn COD");
        don(7L, "online", "pending_confirm", HAN);
        assertEquals(HttpStatus.CONFLICT, status(() -> service.taoLink(5L, EMAIL)), "đã trả");
        don(7L, "online", "pending_payment", NOW);
        assertEquals(HttpStatus.CONFLICT, status(() -> service.taoLink(5L, EMAIL)), "đúng hạn là hết hạn");
        verify(repo, never()).taoGiaoDich(anyLong(), anyString(), any(), any());
    }

    // ---------- giaLap / xuLy ----------

    private void giaoDich(long userId, String gd, String trangThaiDon) {
        when(repo.khoaGiaoDich("TT-1")).thenReturn(Optional.of(new GiaoDich(3L, 5L, userId, gd, trangThaiDon, HAN)));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
    }

    @Test
    void thanhCongXacNhanDon() {
        giaoDich(7L, "created", "pending_payment");
        when(orders.xacNhanDaThanhToan(5L)).thenReturn(1);
        assertEquals(KetQuaThanhToan.HanhDong.XAC_NHAN_DON, service.giaLap("TT-1", "thanh_cong", EMAIL));
        verify(repo).ghiKetQua(eq(3L), eq("success"), isNull(), anyString());
        verify(orders).xacNhanDaThanhToan(5L);
        verify(donHang).baoDaThanhToan(5L, 7L);
    }

    @Test
    void thatBaiChiDanhDauGiaoDich() {
        giaoDich(7L, "created", "pending_payment");
        assertEquals(KetQuaThanhToan.HanhDong.DANH_DAU_THAT_BAI, service.giaLap("TT-1", "that_bai", EMAIL));
        verify(repo).ghiKetQua(eq(3L), eq("failed"), isNull(), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
        verify(donHang).baoThanhToanThatBai(5L, 7L, HAN);
        verify(donHang, never()).baoDaThanhToan(anyLong(), anyLong());
    }

    @Test
    void thatBaiKhiHetHanKhongBaoTraLai() {
        // Đúng mốc hạn taoLink đã từ chối, khách không trả lại được; job hủy quá hạn sẽ báo.
        when(repo.khoaGiaoDich("TT-1")).thenReturn(Optional.of(new GiaoDich(3L, 5L, 7L, "created", "pending_payment", NOW)));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
        assertEquals(KetQuaThanhToan.HanhDong.DANH_DAU_THAT_BAI, service.giaLap("TT-1", "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void donDaHuyRoiCongBaoThatBaiThiKhongBaoThanhToanLai() {
        giaoDich(7L, "created", "cancelled");
        assertEquals(KetQuaThanhToan.HanhDong.DANH_DAU_THAT_BAI, service.giaLap("TT-1", "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void donDaHuyGhiPaidAfterCancelKhongMoLaiDon() {
        giaoDich(7L, "created", "cancelled");
        service.giaLap("TT-1", "thanh_cong", EMAIL);
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("paid_after_cancel"), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void dungLucHanVanNhanThanhToan() {
        when(repo.khoaGiaoDich("TT-1")).thenReturn(Optional.of(new GiaoDich(3L, 5L, 7L, "created", "pending_payment", NOW)));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
        when(orders.xacNhanDaThanhToan(5L)).thenReturn(1);
        assertEquals(KetQuaThanhToan.HanhDong.XAC_NHAN_DON, service.giaLap("TT-1", "thanh_cong", EMAIL));
    }

    @Test
    void tienVeSauHanGhiLatePaymentKhongMoLaiDon() {
        when(repo.khoaGiaoDich("TT-1")).thenReturn(Optional.of(new GiaoDich(3L, 5L, 7L, "created", "pending_payment", NOW.minusSeconds(1))));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
        assertEquals(KetQuaThanhToan.HanhDong.GHI_LATE_PAYMENT, service.giaLap("TT-1", "thanh_cong", EMAIL));
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("late_payment"), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void donDaQuaBuocChoThanhToanThi409KhongGhi() {
        giaoDich(7L, "created", "pending_confirm");
        assertEquals(HttpStatus.CONFLICT, status(() -> service.giaLap("TT-1", "thanh_cong", EMAIL)));
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void baoLaiKhongXuLyLanHai() {
        giaoDich(7L, "success", "pending_confirm");
        assertEquals(KetQuaThanhToan.HanhDong.BO_QUA_DA_XU_LY, service.giaLap("TT-1", "thanh_cong", EMAIL));
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), anyString());
    }

    @Test
    void giaLapTuChoiKetQuaSaiVaGiaoDichNguoiKhac() {
        var sai = assertThrows(LoiApiException.class, () -> service.giaLap("TT-1", "ok", EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, sai.status());
        assertEquals("ket_qua", sai.field());
        giaoDich(8L, "created", "pending_payment");
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.giaLap("TT-1", "thanh_cong", EMAIL)));
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), anyString());
    }
}

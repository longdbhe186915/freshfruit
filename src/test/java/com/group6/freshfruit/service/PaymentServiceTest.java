package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.OrderRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.PaymentRepository;
import com.group6.freshfruit.repository.PaymentRepository.GiaoDich;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
/**
 * Tạo link, lấy URL VNPay đã ký, VNPay báo kết quả (IPN / trang trả về) và nút giả lập thất bại;
 * ghi đúng bảng theo từng hành động; khách chỉ chạm giao dịch của mình.
 */
class ThanhToanServiceTest {
=======
/** Tạo link, cổng giả lập báo kết quả và ghi đúng bảng theo từng hành động; khách chỉ chạm đơn của mình. */
class PaymentServiceTest {
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 3, 0);
    private static final LocalDateTime HAN = NOW.plusMinutes(5);
    private static final String EMAIL = "khach@x.vn";
    private static final String MA = "TT-261213-ABC123";
    private static final String BI_MAT = "bi-mat-chi-de-test";
    private static final BigDecimal TIEN = new BigDecimal("150000.00");

<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
    ThanhToanRepository repo;
    DonHangRepository orders;
    NguoiDungRepository people;
    ThanhToanService service;
    DonHangService donHang;
    Clock clock;

    @BeforeEach
    void setUp() {
        repo = mock(ThanhToanRepository.class);
        orders = mock(DonHangRepository.class);
        people = mock(NguoiDungRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
        // Bean Clock chạy múi VN; service tự đổi sang UTC để so với cột datetime.
        clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), com.group6.freshfruit.util.ThoiGian.VN);
        donHang = mock(DonHangService.class);
        service = taoService(new CongVnpay("TESTTMN", BI_MAT, "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "http://localhost:8080/thanh-toan/vnpay-tra-ve"), true);
    }

    private ThanhToanService taoService(CongVnpay vnpay, boolean giaLapThatBai) {
        return new ThanhToanService(repo, orders, people, clock, donHang, vnpay, giaLapThatBai);
=======
    PaymentRepository repo;
    OrderRepository orders;
    PaymentService service;
    OrderService donHang;

    @BeforeEach
    void setUp() {
        repo = mock(PaymentRepository.class);
        orders = mock(OrderRepository.class);
        var people = mock(UserRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
        // Bean Clock chạy múi VN; service tự đổi sang UTC để so với cột datetime.
        donHang = mock(OrderService.class);
        service = new PaymentService(repo, orders, people, Clock.fixed(NOW.toInstant(ZoneOffset.UTC), com.group6.freshfruit.util.TimeUtil.VN),
                donHang);
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
    }

    private void don(long userId, String phuongThuc, String trangThai, LocalDateTime han) {
        Map<String, Object> d = new HashMap<>();
        d.put("user_id", userId);
        d.put("phuong_thuc", phuongThuc);
        d.put("trang_thai", trangThai);
        d.put("han", han);
        d.put("tong_tien", TIEN);
        when(repo.khoaDon(5L)).thenReturn(Optional.of(d));
    }

    private void giaoDich(long userId, String gd, String trangThaiDon, LocalDateTime han) {
        when(repo.khoaGiaoDich(MA)).thenReturn(Optional.of(new GiaoDich(3L, 5L, userId, gd, trangThaiDon, han, TIEN)));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
    }

    private void giaoDich(long userId, String gd, String trangThaiDon) {
        giaoDich(userId, gd, trangThaiDon, HAN);
    }

    /** Tham số VNPay gửi về (IPN / trang trả về), ký bằng cùng chuỗi bí mật. */
    private static Map<String, String> vnpayBao(String txnRef, String soTien, String responseCode) {
        var p = new TreeMap<String, String>();
        p.put("vnp_TmnCode", "TESTTMN");
        p.put("vnp_Amount", soTien);
        p.put("vnp_BankCode", "NCB");
        p.put("vnp_OrderInfo", "Thanh toan don hang FreshFruit " + MA);
        p.put("vnp_ResponseCode", responseCode);
        p.put("vnp_TransactionStatus", responseCode);
        p.put("vnp_TransactionNo", "14000000");
        p.put("vnp_TxnRef", txnRef);
        p.put("vnp_PayDate", "20261213100100");
        p.put("vnp_SecureHash", CongVnpay.ky(p, BI_MAT));
        return p;
    }

    private static Map<String, String> vnpayBao(String responseCode) {
        return vnpayBao("TT261213ABC123", "15000000", responseCode);
    }

    private static HttpStatus status(Runnable r) {
        return assertThrows(ApiException.class, r::run).status();
    }

    private void khongGhiGi() {
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    // ---------- taoLink ----------

    @Test
    void taoLinkMoiKhiChuaCoGiaoDichConHan() {
        don(7L, "online", "pending_payment", HAN);
        when(repo.giaoDichConHan(5L, NOW)).thenReturn(Optional.empty());
        var link = service.taoLink(5L, EMAIL);
        assertTrue(link.get("url").startsWith("/thanh-toan/vnpay?ma=TT-"));
        verify(repo).taoGiaoDich(eq(5L), eq(link.get("ma_giao_dich")), eq(TIEN), eq(HAN));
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

    // ---------- urlVnpay ----------

    @Test
    void urlVnpayDaKyVaHetHanTheoDon() {
        giaoDich(7L, "created", "pending_payment");
        String url = service.urlVnpay(MA, EMAIL, "203.0.113.5").get("url");
        assertTrue(url.startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?"), url);
        Map<String, String> q = new TreeMap<>();
        for (String cap : URI.create(url).getRawQuery().split("&")) {
            String[] kv = cap.split("=", 2);
            q.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.US_ASCII));
        }
        assertEquals("2.1.0", q.get("vnp_Version"));
        assertEquals("TESTTMN", q.get("vnp_TmnCode"));
        assertEquals("15000000", q.get("vnp_Amount"), "VND nhân 100");
        assertEquals("TT261213ABC123", q.get("vnp_TxnRef"));
        assertEquals("20261213100000", q.get("vnp_CreateDate"), "giờ Việt Nam");
        assertEquals("20261213100500", q.get("vnp_ExpireDate"), "hạn của đơn, giờ Việt Nam");
        assertEquals("203.0.113.5", q.get("vnp_IpAddr"));
        assertEquals("http://localhost:8080/thanh-toan/vnpay-tra-ve", q.get("vnp_ReturnUrl"));
        assertEquals(CongVnpay.ky(q, BI_MAT), q.get("vnp_SecureHash"));
    }

    @Test
    void urlVnpayTuChoiKhiChuaCauHinhHetHanHoacKhongPhaiCuaMinh() {
        giaoDich(7L, "created", "pending_payment");
        var chuaCauHinh = taoService(new CongVnpay("", "", "https://x", "http://y"), true);
        assertEquals(HttpStatus.CONFLICT, status(() -> chuaCauHinh.urlVnpay(MA, EMAIL, "1.1.1.1")));
        giaoDich(7L, "created", "pending_payment", NOW);
        assertEquals(HttpStatus.CONFLICT, status(() -> service.urlVnpay(MA, EMAIL, "1.1.1.1")), "đúng hạn là hết hạn");
        giaoDich(7L, "failed", "pending_payment");
        assertEquals(HttpStatus.CONFLICT, status(() -> service.urlVnpay(MA, EMAIL, "1.1.1.1")), "giao dịch đã có kết quả");
        giaoDich(8L, "created", "pending_payment");
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.urlVnpay(MA, EMAIL, "1.1.1.1")), "giao dịch người khác");
    }

    // ---------- VNPay báo kết quả / xuLy ----------

    @Test
    void vnpayThanhCongXacNhanDon() {
        giaoDich(7L, "created", "pending_payment");
        when(orders.xacNhanDaThanhToan(5L)).thenReturn(1);
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
        var kq = service.vnpayBaoKetQua(vnpayBao("00"));
        assertEquals("00", kq.rspCode());
        assertEquals(MA, kq.ma());
        verify(repo).ghiKetQua(eq(3L), eq("success"), isNull(), contains("\"vnp_TransactionNo\": \"14000000\""));
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), contains("vnp_SecureHash"));
=======
        assertEquals(PaymentResult.HanhDong.XAC_NHAN_DON, service.giaLap("TT-1", "thanh_cong", EMAIL));
        verify(repo).ghiKetQua(eq(3L), eq("success"), isNull(), anyString());
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
        verify(orders).xacNhanDaThanhToan(5L);
        verify(donHang).baoDaThanhToan(5L, 7L);
    }

    @Test
    void vnpayThatBaiChiDanhDauGiaoDich() {
        giaoDich(7L, "created", "pending_payment");
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("24")).rspCode());
=======
        assertEquals(PaymentResult.HanhDong.DANH_DAU_THAT_BAI, service.giaLap("TT-1", "that_bai", EMAIL));
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
        verify(repo).ghiKetQua(eq(3L), eq("failed"), isNull(), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
        verify(donHang).baoThanhToanThatBai(5L, 7L, HAN);
        verify(donHang, never()).baoDaThanhToan(anyLong(), anyLong());
    }

    @Test
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
    void vnpaySaiChuKyKhongGhi() {
        giaoDich(7L, "created", "pending_payment");
        var p = vnpayBao("00");
        p.put("vnp_Amount", "100"); // sửa sau khi ký
        assertEquals("97", service.vnpayBaoKetQua(p).rspCode());
        var khongChuKy = vnpayBao("00");
        khongChuKy.remove("vnp_SecureHash");
        assertEquals("97", service.vnpayBaoKetQua(khongChuKy).rspCode());
        assertEquals(null, service.maHopLe(p));
        khongGhiGi();
    }

    @Test
    void vnpaySaiSoTienHoacKhongThayGiaoDichKhongGhi() {
        giaoDich(7L, "created", "pending_payment");
        assertEquals("04", service.vnpayBaoKetQua(vnpayBao("TT261213ABC123", "100", "00")).rspCode());
        when(repo.khoaGiaoDich("TT-261213-ZZZ999")).thenReturn(Optional.empty());
        assertEquals("01", service.vnpayBaoKetQua(vnpayBao("TT261213ZZZ999", "15000000", "00")).rspCode());
        khongGhiGi();
=======
    void thatBaiKhiHetHanKhongBaoTraLai() {
        // Đúng mốc hạn taoLink đã từ chối, khách không trả lại được; job hủy quá hạn sẽ báo.
        when(repo.khoaGiaoDich("TT-1")).thenReturn(Optional.of(new GiaoDich(3L, 5L, 7L, "created", "pending_payment", NOW)));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
        assertEquals(PaymentResult.HanhDong.DANH_DAU_THAT_BAI, service.giaLap("TT-1", "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void donDaHuyRoiCongBaoThatBaiThiKhongBaoThanhToanLai() {
        giaoDich(7L, "created", "cancelled");
        assertEquals(PaymentResult.HanhDong.DANH_DAU_THAT_BAI, service.giaLap("TT-1", "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
    }

    @Test
    void donDaHuyGhiPaidAfterCancelKhongMoLaiDon() {
        giaoDich(7L, "created", "cancelled");
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("paid_after_cancel"), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void dungLucHanVanNhanThanhToan() {
        giaoDich(7L, "created", "pending_payment", NOW);
        when(orders.xacNhanDaThanhToan(5L)).thenReturn(1);
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(orders).xacNhanDaThanhToan(5L);
=======
        assertEquals(PaymentResult.HanhDong.XAC_NHAN_DON, service.giaLap("TT-1", "thanh_cong", EMAIL));
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
    }

    @Test
    void tienVeSauHanGhiLatePaymentKhongMoLaiDon() {
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
        giaoDich(7L, "created", "pending_payment", NOW.minusSeconds(1));
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
=======
        when(repo.khoaGiaoDich("TT-1")).thenReturn(Optional.of(new GiaoDich(3L, 5L, 7L, "created", "pending_payment", NOW.minusSeconds(1))));
        when(repo.ghiKetQua(eq(3L), anyString(), any(), anyString())).thenReturn(1);
        assertEquals(PaymentResult.HanhDong.GHI_LATE_PAYMENT, service.giaLap("TT-1", "thanh_cong", EMAIL));
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("late_payment"), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void donDaQuaBuocChoThanhToanThiBao02KhongGhi() {
        giaoDich(7L, "created", "pending_confirm");
        assertEquals("02", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        khongGhiGi();
    }

    @Test
    void baoLaiKhongXuLyLanHai() {
        // IPN và trang trả về cùng báo: lần sau thấy giao dịch đã có kết quả.
        giaoDich(7L, "success", "pending_confirm");
<<<<<<< HEAD:src/test/java/com/group6/freshfruit/service/ThanhToanServiceTest.java
        assertEquals("02", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        assertEquals(MA, service.maHopLe(vnpayBao("00")));
        khongGhiGi();
    }

    // ---------- nút giả lập thất bại ----------

    @Test
    void giaLapThatBaiChiDanhDauGiaoDich() {
        giaoDich(7L, "created", "pending_payment");
        assertEquals(KetQuaThanhToan.HanhDong.DANH_DAU_THAT_BAI, service.giaLap(MA, "that_bai", EMAIL));
        verify(repo).ghiKetQua(eq(3L), eq("failed"), isNull(), anyString());
        verify(donHang).baoThanhToanThatBai(5L, 7L, HAN);
    }

    @Test
    void thatBaiKhiHetHanKhongBaoTraLai() {
        // Đúng mốc hạn taoLink đã từ chối, khách không trả lại được; job hủy quá hạn sẽ báo.
        giaoDich(7L, "created", "pending_payment", NOW);
        assertEquals(KetQuaThanhToan.HanhDong.DANH_DAU_THAT_BAI, service.giaLap(MA, "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void donDaHuyRoiBaoThatBaiThiKhongBaoThanhToanLai() {
        giaoDich(7L, "created", "cancelled");
        assertEquals(KetQuaThanhToan.HanhDong.DANH_DAU_THAT_BAI, service.giaLap(MA, "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void giaLapKhongChoThanhCongVaKhongChoGiaoDichNguoiKhac() {
        var thanhCong = assertThrows(LoiApiException.class, () -> service.giaLap(MA, "thanh_cong", EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, thanhCong.status());
        assertEquals("ket_qua", thanhCong.field());
=======
        assertEquals(PaymentResult.HanhDong.BO_QUA_DA_XU_LY, service.giaLap("TT-1", "thanh_cong", EMAIL));
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), anyString());
    }

    @Test
    void giaLapTuChoiKetQuaSaiVaGiaoDichNguoiKhac() {
        var sai = assertThrows(ApiException.class, () -> service.giaLap("TT-1", "ok", EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, sai.status());
        assertEquals("ket_qua", sai.field());
>>>>>>> origin/develop:src/test/java/com/group6/freshfruit/service/PaymentServiceTest.java
        giaoDich(8L, "created", "pending_payment");
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.giaLap(MA, "that_bai", EMAIL)));
        giaoDich(7L, "created", "pending_payment");
        var tat = taoService(new CongVnpay("TESTTMN", BI_MAT, "https://x", "http://y"), false);
        assertEquals(HttpStatus.NOT_FOUND, status(() -> tat.giaLap(MA, "that_bai", EMAIL)), "đã tắt giả lập");
        khongGhiGi();
    }

    // ---------- CongVnpay ----------

    @Test
    void maGiaoDichDoiQuaLaiTxnRef() {
        assertEquals("TT261213ABC123", CongVnpay.txnRef(MA));
        assertEquals(MA, CongVnpay.maTuTxnRef("TT261213ABC123"));
        assertEquals("15000000", CongVnpay.soTienGui(TIEN));
    }

    @Test
    void chuKyDoiKhiThamSoDoi() {
        var cong = new CongVnpay("TESTTMN", BI_MAT, "https://x", "http://y");
        var p = vnpayBao("00");
        assertTrue(cong.dungChuKy(p));
        p.put("vnp_ResponseCode", "24");
        assertTrue(!cong.dungChuKy(p));
        assertTrue(!new CongVnpay("TESTTMN", "", "https://x", "http://y").dungChuKy(vnpayBao("00")), "chưa cấu hình");
    }
}

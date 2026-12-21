package com.group6.freshfruit.service.payment;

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
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.payment.PaymentRepository;
import com.group6.freshfruit.repository.payment.PaymentRepository.GiaoDich;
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
import com.group6.freshfruit.service.order.OrderService;

/**
 * Tạo link, lấy URL VNPay đã ký, VNPay báo kết quả (IPN / trang trả về) và nút giả lập thất bại;
 * ghi đúng bảng theo từng hành động; khách chỉ chạm giao dịch của mình.
 */
class PaymentServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 3, 0);
    private static final LocalDateTime HAN = NOW.plusMinutes(5);
    private static final String EMAIL = "khach@x.vn";
    private static final String MA = "TT-261213-ABC123";
    private static final String BI_MAT = "bi-mat-chi-de-test";
    private static final BigDecimal TIEN = new BigDecimal("150000.00");

    PaymentRepository repo;
    OrderRepository orders;
    UserRepository people;
    PaymentService service;
    OrderService donHang;
    Clock clock;

    @BeforeEach
    void setUp() {
        repo = mock(PaymentRepository.class);
        orders = mock(OrderRepository.class);
        people = mock(UserRepository.class);
        when(people.userId(EMAIL)).thenReturn(Optional.of(7L));
        // Bean Clock chạy múi VN; service tự đổi sang UTC để so với cột datetime.
        clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), com.group6.freshfruit.util.TimeUtil.VN);
        donHang = mock(OrderService.class);
        service = taoService(new CongVnpay("TESTTMN", BI_MAT, "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "http://localhost:8080/thanh-toan/vnpay-tra-ve"));
    }

    private PaymentService taoService(CongVnpay vnpay) {
        return new PaymentService(repo, orders, people, clock, donHang, vnpay);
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
        when(repo.ghiKetQua(eq(3L), anyString(), any(), any(), anyString())).thenReturn(1);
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
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), any(), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    // ---------- doiSangCod ----------

    @Test
    void doiSangCodKhiConHanThiDongLinkVnpayVaVaoHangChoXacNhan() {
        don(7L, "online", "pending_payment", HAN);
        when(orders.doiSangCod(5L)).thenReturn(1);
        service.doiSangCod(5L, EMAIL);
        verify(repo).dongGiaoDichMo(5L);
        verify(donHang).baoDaThanhToan(5L, 7L);
    }

    @Test
    void khongDoiSangCodKhiDonDaTraQuaHanVuotTranHoacCuaNguoiKhac() {
        don(7L, "online", "pending_confirm", HAN);
        assertEquals(HttpStatus.CONFLICT, status(() -> service.doiSangCod(5L, EMAIL)));
        don(7L, "online", "pending_payment", NOW);
        assertEquals(HttpStatus.CONFLICT, status(() -> service.doiSangCod(5L, EMAIL)));
        don(8L, "online", "pending_payment", HAN);
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.doiSangCod(5L, EMAIL)));
        don(7L, "online", "pending_payment", HAN);
        repo.khoaDon(5L).orElseThrow().put("tong_tien", new BigDecimal("5000001"));
        assertEquals(HttpStatus.BAD_REQUEST, status(() -> service.doiSangCod(5L, EMAIL)));
        verify(orders, never()).doiSangCod(anyLong());
        verify(repo, never()).dongGiaoDichMo(anyLong());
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
        var chuaCauHinh = taoService(new CongVnpay("", "", "https://x", "http://y"));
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
        var kq = service.vnpayBaoKetQua(vnpayBao("00"));
        assertEquals("00", kq.rspCode());
        assertEquals(MA, kq.ma());
        verify(repo).ghiKetQua(eq(3L), eq("success"), isNull(), eq(1), contains("\"vnp_TransactionNo\": \"14000000\""));
        verify(repo, never()).ghiKetQua(anyLong(), anyString(), any(), any(), contains("vnp_SecureHash"));
        verify(orders).xacNhanDaThanhToan(5L);
        verify(donHang).baoDaThanhToan(5L, 7L);
    }

    @Test
    void vnpayThatBaiChiDanhDauGiaoDich() {
        giaoDich(7L, "created", "pending_payment");
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("24")).rspCode());
        verify(repo).ghiKetQua(eq(3L), eq("failed"), isNull(), eq(1), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
        verify(donHang).baoThanhToanThatBai(5L, 7L, HAN);
        verify(donHang, never()).baoDaThanhToan(anyLong(), anyLong());
    }

    @Test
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
    }

    @Test
    void donDaHuyGhiPaidAfterCancelKhongMoLaiDon() {
        giaoDich(7L, "created", "cancelled");
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("paid_after_cancel"), eq(1), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void dungLucHanVanNhanThanhToan() {
        giaoDich(7L, "created", "pending_payment", NOW);
        when(orders.xacNhanDaThanhToan(5L)).thenReturn(1);
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(orders).xacNhanDaThanhToan(5L);
    }

    @Test
    void tienVeSauHanGhiLatePaymentKhongMoLaiDon() {
        giaoDich(7L, "created", "pending_payment", NOW.minusSeconds(1));
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("late_payment"), eq(1), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void donDaQuaBuocChoThanhToanVanGhiLatePaymentKhongDoiDon() {
        giaoDich(7L, "created", "pending_confirm");
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("late_payment"), eq(1), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
    }

    @Test
    void doiSangCodRoiVnpayBaoDaTraThiGhiLatePayment() {
        // doiSangCod đã đóng link (expired) và đơn vào pending_confirm; tiền VNPay về sau đó vẫn phải có dấu vết.
        giaoDich(7L, "expired", "pending_confirm");
        assertEquals("00", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        verify(repo).ghiKetQua(eq(3L), eq("success"), eq("late_payment"), eq(1), anyString());
        verify(orders, never()).xacNhanDaThanhToan(anyLong());
        verify(donHang, never()).baoDaThanhToan(anyLong(), anyLong());
    }

    @Test
    void baoLaiKhongXuLyLanHai() {
        // IPN và trang trả về cùng báo: lần sau thấy giao dịch đã có kết quả.
        giaoDich(7L, "success", "pending_confirm");
        assertEquals("02", service.vnpayBaoKetQua(vnpayBao("00")).rspCode());
        assertEquals(MA, service.maHopLe(vnpayBao("00")));
        khongGhiGi();
    }

    // ---------- nút giả lập thất bại ----------

    @Test
    void giaLapThatBaiChiDanhDauGiaoDich() {
        giaoDich(7L, "created", "pending_payment");
        assertEquals(PaymentResult.HanhDong.DANH_DAU_THAT_BAI, service.giaLap(MA, "that_bai", EMAIL));
        verify(repo).ghiKetQua(eq(3L), eq("failed"), isNull(), isNull(), anyString()); // giả lập: không có chữ ký
        verify(donHang).baoThanhToanThatBai(5L, 7L, HAN);
    }

    @Test
    void thatBaiKhiHetHanKhongBaoTraLai() {
        // Đúng mốc hạn taoLink đã từ chối, khách không trả lại được; job hủy quá hạn sẽ báo.
        giaoDich(7L, "created", "pending_payment", NOW);
        assertEquals(PaymentResult.HanhDong.DANH_DAU_THAT_BAI, service.giaLap(MA, "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void donDaHuyRoiBaoThatBaiThiKhongBaoThanhToanLai() {
        giaoDich(7L, "created", "cancelled");
        assertEquals(PaymentResult.HanhDong.DANH_DAU_THAT_BAI, service.giaLap(MA, "that_bai", EMAIL));
        verify(donHang, never()).baoThanhToanThatBai(anyLong(), anyLong(), any());
    }

    @Test
    void giaLapKhongChoThanhCongVaKhongChoGiaoDichNguoiKhac() {
        var thanhCong = assertThrows(ApiException.class, () -> service.giaLap(MA, "thanh_cong", EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, thanhCong.status());
        assertEquals("ket_qua", thanhCong.field());
        giaoDich(8L, "created", "pending_payment");
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.giaLap(MA, "that_bai", EMAIL)));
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

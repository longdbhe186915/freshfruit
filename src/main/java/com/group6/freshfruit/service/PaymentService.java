package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.OrderRepository;
import com.group6.freshfruit.repository.UserRepository;
import com.group6.freshfruit.repository.PaymentRepository;
import com.group6.freshfruit.repository.PaymentRepository.GiaoDich;
import com.group6.freshfruit.util.DocumentCode;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
<<<<<<< HEAD:src/main/java/com/group6/freshfruit/service/ThanhToanService.java
 * Thanh toán online qua cổng VNPay (SPEC feat-dat-hang 2.5).
 * LUỒNG: customer/payment/cong-gia-lap.html (trang /thanh-toan/vnpay), ket-qua-thanh-toan.html
 *        + js/customer/cong-gia-lap.js, ket-qua-thanh-toan.js
 *        -> ThanhToanController / TrangDonHangController -> ThanhToanService -> CongVnpay (ký, kiểm chữ ký),
 *           ThanhToanRepository (payment_transactions), DonHangRepository (orders).
 * LƯU Ý KHI SỬA:
 * - Quyết định nằm ở KetQuaThanhToan.quyetDinh (thuần, có test). IPN, trang VNPay trả về và nút giả lập thất bại
 *   đều đi qua xuLy(), không viết đường xử lý thứ hai.
 * - Chỉ tin kết quả có chữ ký đúng (vnpayBaoKetQua kiểm chữ ký, mã giao dịch, số tiền trước khi xuLy).
 * - Khóa: taoLink khóa đơn; xuLy khóa giao dịch + đơn. Báo lại kết quả (IPN và trang trả về cùng tới) không xử lý lần hai.
 * - Ngoại lệ `late_payment`, `paid_after_cancel` không mở lại đơn; shop xử lý ngoài hệ thống.
 * - Số tiền VNPay báo khác số tiền giao dịch: không ghi gì, trả RspCode 04 (VNPay sẽ không coi là thành công).
 * - Nút giả lập chỉ cho thanh toán thất bại (test hết hạn); tắt bằng freshfruit.vnpay.gia-lap-that-bai=false.
 * - Thông báo đi qua DonHangService: trả xong mới báo shop có đơn mới; thất bại còn hạn chỉ báo khách.
=======
 * Thanh toán online qua cổng giả lập (SPEC feat-dat-hang 2.5).
 * LUỒNG: customer/payment/cong-gia-lap.html, ket-qua-thanh-toan.html + js/customer/cong-gia-lap.js, ket-qua-thanh-toan.js
 *        -> PaymentController -> PaymentService -> PaymentRepository (payment_transactions), OrderRepository (orders).
 * LƯU Ý KHI SỬA:
 * - Quyết định nằm ở PaymentResult.quyetDinh (thuần, có test). Cổng giả lập (giaLap) đi qua xuLy();
 *   khi nối cổng thật, IPN kiểm chữ ký trước rồi gọi cùng xuLy(), không viết đường xử lý thứ hai.
 * - Khóa: taoLink khóa đơn; xuLy khóa giao dịch + đơn. Báo lại kết quả không xử lý lần hai.
 * - Ngoại lệ `late_payment`, `paid_after_cancel` không mở lại đơn; shop xử lý ngoài hệ thống.
 * - Không còn `amount_mismatch`: cổng giả lập trả đúng `amount` của giao dịch.
 * - Thông báo đi qua OrderService: trả xong mới báo shop có đơn mới; thất bại còn hạn chỉ báo khách.
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/service/PaymentService.java
 */
@Service
@Transactional
public class PaymentService {

    static final String THAT_BAI = "that_bai";

<<<<<<< HEAD:src/main/java/com/group6/freshfruit/service/ThanhToanService.java
    /** Kết quả xử lý tham số VNPay gửi về. `rspCode`, `message` trả cho IPN; `ma` là mã giao dịch (null nếu không tìm ra). */
    public record KetQuaVnpay(String rspCode, String message, String ma) {}

    private final ThanhToanRepository giaoDich;
    private final DonHangRepository orders;
    private final NguoiDungRepository people;
    private final Clock clock;
    private final DonHangService donHang;
    private final CongVnpay vnpay;
    private final boolean choGiaLapThatBai;

    /** `clock`: bean ở config/DongHoConfig; so với cột datetime qua ThoiGian.utc(clock). Test truyền Clock.fixed. */
    ThanhToanService(ThanhToanRepository giaoDich, DonHangRepository orders, NguoiDungRepository people, Clock clock,
            DonHangService donHang, CongVnpay vnpay,
            @Value("${freshfruit.vnpay.gia-lap-that-bai:true}") boolean choGiaLapThatBai) {
=======
    private final PaymentRepository giaoDich;
    private final OrderRepository orders;
    private final UserRepository people;
    private final Clock clock;
    private final OrderService donHang;

    /** `clock`: bean ở config/ClockConfig; so với cột datetime qua TimeUtil.utc(clock). Test truyền Clock.fixed. */
    PaymentService(PaymentRepository giaoDich, OrderRepository orders, UserRepository people, Clock clock,
            OrderService donHang) {
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/service/PaymentService.java
        this.giaoDich = giaoDich;
        this.orders = orders;
        this.people = people;
        this.clock = clock;
        this.donHang = donHang;
        this.vnpay = vnpay;
        this.choGiaLapThatBai = choGiaLapThatBai;
    }

    /**
     * Tạo link thanh toán cho đơn online của mình đang chờ thanh toán và còn hạn.
     * Đã có giao dịch `created` còn hạn thì trả lại link đó, để một đơn chỉ có một link sống.
     */
    public Map<String, String> taoLink(long orderId, String email) {
        long userId = user(email);
        var don = giaoDich.khoaDon(orderId).filter(d -> userId == ((Number) d.get("user_id")).longValue())
                .orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        if (!"online".equals(don.get("phuong_thuc"))) throw ApiException.conflict(null, "Đơn này trả khi nhận hàng (COD).");
        if (!"pending_payment".equals(don.get("trang_thai"))) throw ApiException.conflict(null, "Đơn không còn chờ thanh toán.");
        LocalDateTime han = ngay(don.get("han"));
<<<<<<< HEAD:src/main/java/com/group6/freshfruit/service/ThanhToanService.java
        LocalDateTime now = ThoiGian.utc(clock);
        if (han == null || !now.isBefore(han)) throw LoiApiException.conflict(null, DonHangRepository.LY_DO_QUA_HAN);
=======
        LocalDateTime now = TimeUtil.utc(clock);
        if (han == null || !now.isBefore(han)) throw ApiException.conflict(null, "Đơn đã quá hạn thanh toán.");
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/service/PaymentService.java

        String ma = giaoDich.giaoDichConHan(orderId, now).orElseGet(() -> {
            String moi = DocumentCode.tao("TT");
            giaoDich.taoGiaoDich(orderId, moi, (BigDecimal) don.get("tong_tien"), han);
            return moi;
        });
        return Map.of("ma_giao_dich", ma, "url", "/thanh-toan/vnpay?ma=" + ma);
    }

<<<<<<< HEAD:src/main/java/com/group6/freshfruit/service/ThanhToanService.java
    /**
     * URL sang VNPay (đã ký) cho giao dịch của chính khách, còn chờ trả và còn hạn.
     * Hạn trên VNPay (vnp_ExpireDate) bằng hạn thanh toán của đơn.
     */
    public Map<String, String> urlVnpay(String ma, String email, String ip) {
        if (!vnpay.daCauHinh()) {
            throw LoiApiException.conflict(null, "Thanh toán VNPay đang tạm gián đoạn. Bạn vui lòng thử lại sau ít phút.");
        }
        var gd = cuaKhach(ma, email);
        LocalDateTime now = ThoiGian.utc(clock);
        if (!"created".equals(gd.trangThaiGd()) || !"pending_payment".equals(gd.trangThaiDon())) {
            throw LoiApiException.conflict(null, "Đơn hàng không còn chờ thanh toán.");
        }
        if (gd.hanThanhToan() == null || !now.isBefore(gd.hanThanhToan())) {
            throw LoiApiException.conflict(null, DonHangRepository.LY_DO_QUA_HAN);
        }
        String url = vnpay.taoUrl(ma, gd.soTien(), "Thanh toan don hang FreshFruit " + ma, gioVn(now), gioVn(gd.hanThanhToan()), ip);
        return Map.of("url", url);
    }

    /**
     * Nút giả lập trên trang thanh toán: chỉ cho kết quả thất bại, để thử trả lại và hết hạn.
     * Thanh toán thành công chỉ đến từ VNPay (vnpayBaoKetQua).
     */
    public KetQuaThanhToan.HanhDong giaLap(String ma, String ketQua, String email) {
        if (!choGiaLapThatBai) throw LoiApiException.notFound("Không có chức năng này.");
        if (!THAT_BAI.equals(ketQua)) {
            throw LoiApiException.invalid("ket_qua", "Chỉ giả lập được thanh toán thất bại; thanh toán thật qua VNPay.");
        }
        return xuLy(cuaKhach(ma, email), false, "{\"gia_lap\": true, \"ket_qua\": \"" + THAT_BAI + "\"}");
    }

    /**
     * VNPay báo kết quả (IPN gọi từ máy chủ VNPay, hoặc trang trả về sau khi khách trả). Không cần đăng nhập: chỉ tin
     * khi chữ ký đúng. Thứ tự kiểm theo tài liệu VNPay: chữ ký (97), giao dịch (01), số tiền (04), đã xử lý (02), xong (00).
     * Thành công khi vnp_ResponseCode và vnp_TransactionStatus đều là 00.
     */
    public KetQuaVnpay vnpayBaoKetQua(Map<String, String> params) {
        if (!vnpay.dungChuKy(params)) return new KetQuaVnpay("97", "Invalid Checksum", null);
        String ma = CongVnpay.maTuTxnRef(params.get("vnp_TxnRef"));
        var gd = ma == null ? null : giaoDich.khoaGiaoDich(ma).orElse(null);
        if (gd == null) return new KetQuaVnpay("01", "Order not found", null);
        if (!CongVnpay.soTienGui(gd.soTien()).equals(params.get("vnp_Amount"))) {
            return new KetQuaVnpay("04", "Invalid amount", ma);
        }
        boolean thanhCong = "00".equals(params.get("vnp_ResponseCode")) && "00".equals(params.get("vnp_TransactionStatus"));
        // Đơn đã qua bước chờ thanh toán bằng đường khác (KHONG_HOP_LE) hoặc giao dịch đã có kết quả: không ghi gì thêm.
        var duKien = KetQuaThanhToan.quyetDinh(gd.trangThaiDon(), gd.hanThanhToan(), gd.trangThaiGd(), thanhCong,
                ThoiGian.utc(clock));
        if (duKien == KetQuaThanhToan.HanhDong.KHONG_HOP_LE || duKien == KetQuaThanhToan.HanhDong.BO_QUA_DA_XU_LY) {
            return new KetQuaVnpay("02", "Order already confirmed", ma);
        }
        xuLy(gd, thanhCong, payload(params));
        return new KetQuaVnpay("00", "Confirm Success", ma);
=======
    /** Cổng giả lập báo kết quả. Chỉ chủ đơn bấm được; sau đó đi chung đường với IPN. */
    public PaymentResult.HanhDong giaLap(String ma, String ketQua, String email) {
        boolean thanhCong = switch (ketQua == null ? "" : ketQua) {
            case THANH_CONG -> true;
            case THAT_BAI -> false;
            default -> throw ApiException.invalid("ket_qua", "Kết quả phải là thanh_cong hoặc that_bai.");
        };
        long userId = user(email);
        var gd = giaoDich.khoaGiaoDich(ma).filter(g -> g.userId() == userId)
                .orElseThrow(() -> ApiException.notFound("Không có giao dịch này."));
        return xuLy(gd, thanhCong, "{\"gia_lap\": true, \"ket_qua\": \"" + (thanhCong ? THANH_CONG : THAT_BAI) + "\"}");
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/service/PaymentService.java
    }

    private PaymentResult.HanhDong xuLy(GiaoDich gd, boolean thanhCong, String payload) {
        var hanhDong = PaymentResult.quyetDinh(gd.trangThaiDon(), gd.hanThanhToan(), gd.trangThaiGd(), thanhCong,
                TimeUtil.utc(clock));
        switch (hanhDong) {
            case XAC_NHAN_DON -> {
                ghi(gd, "success", null, payload);
                if (orders.xacNhanDaThanhToan(gd.orderId()) == 0) {
                    throw ApiException.conflict(null, "Đơn không còn chờ thanh toán, hãy tải lại.");
                }
                donHang.baoDaThanhToan(gd.orderId(), gd.userId());
            }
            case DANH_DAU_THAT_BAI -> {
                ghi(gd, "failed", null, payload);
                // Chỉ đơn còn chờ trả và còn hạn mới trả lại được (taoLink); đơn đã hủy hoặc hết hạn thì không báo.
                if ("pending_payment".equals(gd.trangThaiDon()) && gd.hanThanhToan() != null
                        && TimeUtil.utc(clock).isBefore(gd.hanThanhToan())) {
                    donHang.baoThanhToanThatBai(gd.orderId(), gd.userId(), gd.hanThanhToan());
                }
            }
            case GHI_LATE_PAYMENT -> ghi(gd, "success", "late_payment", payload);
            case GHI_PAID_AFTER_CANCEL -> ghi(gd, "success", "paid_after_cancel", payload);
            case BO_QUA_DA_XU_LY -> { }
            case KHONG_HOP_LE -> throw ApiException.conflict(null, "Đơn không còn chờ thanh toán.");
        }
        return hanhDong;
    }

    private void ghi(GiaoDich gd, String trangThai, String ngoaiLe, String payload) {
        // Đã khóa giao dịch nên 0 dòng chỉ xảy ra khi khóa bị bỏ; báo lỗi để transaction hoàn tác.
        if (giaoDich.ghiKetQua(gd.id(), trangThai, ngoaiLe, payload) == 0) {
            throw ApiException.conflict(null, "Giao dịch đã có kết quả, hãy tải lại.");
        }
    }


    /** Mã giao dịch trong tham số VNPay gửi về nếu chữ ký đúng; sai thì null. Chỉ đọc. */
    @Transactional(readOnly = true)
    public String maHopLe(Map<String, String> params) {
        return vnpay.dungChuKy(params) ? CongVnpay.maTuTxnRef(params.get("vnp_TxnRef")) : null;
    }

    /** Trang kết quả và trang thanh toán VNPay: chỉ đọc. Giờ trả ra là giờ Việt Nam. */
    @Transactional(readOnly = true)
    public Map<String, Object> ketQua(String ma, String email) {
        long userId = user(email);
        var r = giaoDich.ketQua(ma).filter(x -> userId == ((Number) x.get("user_id")).longValue())
                .orElseThrow(() -> ApiException.notFound("Không có giao dịch này."));
        LocalDateTime han = ngay(r.get("han"));
        var out = new LinkedHashMap<String, Object>(r);
        out.remove("user_id");
<<<<<<< HEAD:src/main/java/com/group6/freshfruit/service/ThanhToanService.java
        out.put("han", ThoiGian.sangVn(han));
        out.put("han_thanh_toan", DonHangService.hanIso(han)); // cho đếm ngược ở trang thanh toán VNPay
        out.put("gia_lap_that_bai", choGiaLapThatBai);
=======
        out.put("han", TimeUtil.sangVn(han));
        out.put("han_thanh_toan", OrderService.hanIso(han)); // cho đếm ngược ở cổng mô phỏng
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/service/PaymentService.java
        out.put("co_the_tra_lai", "pending_payment".equals(r.get("trang_thai_don")) && han != null
                && TimeUtil.utc(clock).isBefore(han));
        return out;
    }

    /** Giao dịch (đã khóa) của chính khách; của người khác thì coi như không có. */
    private GiaoDich cuaKhach(String ma, String email) {
        long userId = user(email);
        return giaoDich.khoaGiaoDich(ma).filter(g -> g.userId() == userId)
                .orElseThrow(() -> LoiApiException.notFound("Không có giao dịch này."));
    }

    /** Lưu nguyên tham số VNPay gửi về (trừ chữ ký) làm `payload` JSON. */
    static String payload(Map<String, String> params) {
        return new TreeMap<>(params).entrySet().stream()
                .filter(e -> e.getKey().startsWith("vnp_") && !e.getKey().startsWith("vnp_SecureHash"))
                .map(e -> chuoiJson(e.getKey()) + ": " + chuoiJson(e.getValue()))
                .collect(Collectors.joining(", ", "{", "}"));
    }

    private static String chuoiJson(String s) {
        var b = new StringBuilder("\"");
        for (char c : (s == null ? "" : s).toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private static LocalDateTime gioVn(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(ThoiGian.VN).toLocalDateTime();
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }

    /** Connector/J trả cột DATETIME là LocalDateTime giữ nguyên giờ lưu (UTC), không đổi múi giờ. */
    private static LocalDateTime ngay(Object v) {
        return (LocalDateTime) v;
    }
}

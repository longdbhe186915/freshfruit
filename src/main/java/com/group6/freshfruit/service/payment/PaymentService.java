package com.group6.freshfruit.service.payment;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.order.OrderRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.payment.PaymentRepository;
import com.group6.freshfruit.repository.payment.PaymentRepository.GiaoDich;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.order.OrderService;

/**
 * Thanh toán online qua cổng VNPay (SPEC feat-dat-hang 2.5).
 * LUỒNG: customer/payment/cong-gia-lap.html (trang /thanh-toan/vnpay), ket-qua-thanh-toan.html
 *        + js/customer/cong-gia-lap.js, ket-qua-thanh-toan.js
 *        -> PaymentController / OrderPageController -> PaymentService -> CongVnpay (ký, kiểm chữ ký),
 *           PaymentRepository (payment_transactions), OrderRepository (orders).
 * LƯU Ý KHI SỬA:
 * - Quyết định nằm ở PaymentResult.quyetDinh (thuần, có test). IPN, trang VNPay trả về và nút giả lập thất bại
 *   đều đi qua xuLy(), không viết đường xử lý thứ hai.
 * - Chỉ tin kết quả có chữ ký đúng (vnpayBaoKetQua kiểm chữ ký, mã giao dịch, số tiền trước khi xuLy).
 * - Khóa: taoLink khóa đơn; xuLy khóa giao dịch + đơn. Báo lại kết quả (IPN và trang trả về cùng tới) không xử lý lần hai.
 * - Ngoại lệ `late_payment`, `paid_after_cancel` không mở lại đơn; shop xử lý ngoài hệ thống.
 * - Số tiền VNPay báo khác số tiền giao dịch: không ghi gì, trả RspCode 04 (VNPay sẽ không coi là thành công).
 * - giaLap() không còn API gọi tới (đã bỏ nút và endpoint), chỉ test gọi; chỉ cho kết quả thất bại.
 * - Thông báo đi qua OrderService: trả xong mới báo shop có đơn mới; thất bại còn hạn chỉ báo khách.
 */
@Service
@Transactional
public class PaymentService {

    static final String THAT_BAI = "that_bai";

    /** Kết quả xử lý tham số VNPay gửi về. `rspCode`, `message` trả cho IPN; `ma` là mã giao dịch (null nếu không tìm ra). */
    public record KetQuaVnpay(String rspCode, String message, String ma) {}

    private final PaymentRepository giaoDich;
    private final OrderRepository orders;
    private final UserRepository people;
    private final Clock clock;
    private final OrderService donHang;
    private final CongVnpay vnpay;

    /** `clock`: bean ở config/ClockConfig; so với cột datetime qua TimeUtil.utc(clock). Test truyền Clock.fixed. */
    PaymentService(PaymentRepository giaoDich, OrderRepository orders, UserRepository people, Clock clock,
            OrderService donHang, CongVnpay vnpay) {
        this.giaoDich = giaoDich;
        this.orders = orders;
        this.people = people;
        this.clock = clock;
        this.donHang = donHang;
        this.vnpay = vnpay;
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
        LocalDateTime now = TimeUtil.utc(clock);
        if (han == null || !now.isBefore(han)) throw ApiException.conflict(null, OrderRepository.LY_DO_QUA_HAN);

        String ma = giaoDich.giaoDichConHan(orderId, now).orElseGet(() -> {
            String moi = DocumentCode.tao("TT");
            giaoDich.taoGiaoDich(orderId, moi, (BigDecimal) don.get("tong_tien"), han);
            return moi;
        });
        return Map.of("ma_giao_dich", ma, "url", "/thanh-toan/vnpay?ma=" + ma);
    }

    /**
     * Khách đang trả online bấm "Đổi phương thức" rồi chọn COD ở trang thanh toán: đơn của mình, online, còn chờ trả,
     * còn hạn và tổng không quá trần COD thì đổi sang COD, đóng link VNPay đang mở, đơn vào hàng chờ cửa hàng xác nhận.
     * Giữ nguyên hàng đã giữ, voucher và điểm. Khóa đơn trước, nên VNPay báo "đã trả" cùng lúc thì một bên phải chờ:
     * đơn đã trả xong thì không đổi được nữa (409).
     */
    public void doiSangCod(long orderId, String email) {
        long userId = user(email);
        var don = giaoDich.khoaDon(orderId).filter(d -> userId == ((Number) d.get("user_id")).longValue())
                .orElseThrow(() -> ApiException.notFound("Không có đơn này."));
        if (!"online".equals(don.get("phuong_thuc")) || !"pending_payment".equals(don.get("trang_thai"))) {
            throw ApiException.conflict(null, "Đơn không còn chờ thanh toán.");
        }
        LocalDateTime han = ngay(don.get("han"));
        if (han == null || !TimeUtil.utc(clock).isBefore(han)) throw ApiException.conflict(null, OrderRepository.LY_DO_QUA_HAN);
        if (((BigDecimal) don.get("tong_tien")).compareTo(OrderService.COD_TOI_DA) > 0) {
            throw ApiException.invalid("phuong_thuc", OrderService.LOI_COD_VUOT);
        }
        giaoDich.dongGiaoDichMo(orderId);
        if (orders.doiSangCod(orderId) == 0) throw ApiException.conflict(null, "Đơn không còn chờ thanh toán.");
        donHang.baoDaThanhToan(orderId, userId); // cùng thông báo như đơn vừa vào hàng chờ xác nhận
    }

    /**
     * URL sang VNPay (đã ký) cho giao dịch của chính khách, còn chờ trả và còn hạn.
     * Hạn trên VNPay (vnp_ExpireDate) bằng hạn thanh toán của đơn.
     */
    public Map<String, String> urlVnpay(String ma, String email, String ip) {
        if (!vnpay.daCauHinh()) {
            throw ApiException.conflict(null, "Thanh toán VNPay đang tạm gián đoạn. Bạn vui lòng thử lại sau ít phút.");
        }
        var gd = cuaKhach(ma, email);
        LocalDateTime now = TimeUtil.utc(clock);
        if (!"created".equals(gd.trangThaiGd()) || !"pending_payment".equals(gd.trangThaiDon())) {
            throw ApiException.conflict(null, "Đơn hàng không còn chờ thanh toán.");
        }
        if (gd.hanThanhToan() == null || !now.isBefore(gd.hanThanhToan())) {
            throw ApiException.conflict(null, OrderRepository.LY_DO_QUA_HAN);
        }
        String url = vnpay.taoUrl(ma, gd.soTien(), "Thanh toan don hang FreshFruit " + ma, gioVn(now), gioVn(gd.hanThanhToan()), ip);
        return Map.of("url", url);
    }

    /**
     * Giả lập kết quả cho test: chỉ thất bại, để thử trả lại và hết hạn. Thanh toán thành công chỉ đến từ VNPay (vnpayBaoKetQua).
     * shortcut: giữ vì HoanTienGiaLapDbTest, RevenueReportDbTest còn gọi; bỏ khi các test đó chuyển sang IPN có chữ ký như OrderFlowTest.
     */
    public PaymentResult.HanhDong giaLap(String ma, String ketQua, String email) {
        if (!THAT_BAI.equals(ketQua)) {
            throw ApiException.invalid("ket_qua", "Chỉ giả lập được thanh toán thất bại; thanh toán thật qua VNPay.");
        }
        return xuLy(cuaKhach(ma, email), false, null, "{\"gia_lap\": true, \"ket_qua\": \"" + THAT_BAI + "\"}");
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
        // Giao dịch đã có kết quả: không ghi gì thêm.
        var duKien = PaymentResult.quyetDinh(gd.trangThaiDon(), gd.hanThanhToan(), gd.trangThaiGd(), thanhCong,
                TimeUtil.utc(clock));
        if (duKien == PaymentResult.HanhDong.BO_QUA_DA_XU_LY) {
            return new KetQuaVnpay("02", "Order already confirmed", ma);
        }
        xuLy(gd, thanhCong, 1, payload(params)); // chữ ký đã kiểm ở đầu hàm
        return new KetQuaVnpay("00", "Confirm Success", ma);
    }

    private PaymentResult.HanhDong xuLy(GiaoDich gd, boolean thanhCong, Integer chuKy, String payload) {
        var hanhDong = PaymentResult.quyetDinh(gd.trangThaiDon(), gd.hanThanhToan(), gd.trangThaiGd(), thanhCong,
                TimeUtil.utc(clock));
        switch (hanhDong) {
            case XAC_NHAN_DON -> {
                ghi(gd, "success", null, chuKy, payload);
                if (orders.xacNhanDaThanhToan(gd.orderId()) == 0) {
                    throw ApiException.conflict(null, "Đơn không còn chờ thanh toán, hãy tải lại.");
                }
                donHang.baoDaThanhToan(gd.orderId(), gd.userId());
            }
            case DANH_DAU_THAT_BAI -> {
                ghi(gd, "failed", null, chuKy, payload);
                // Chỉ đơn còn chờ trả và còn hạn mới trả lại được (taoLink); đơn đã hủy hoặc hết hạn thì không báo.
                if ("pending_payment".equals(gd.trangThaiDon()) && gd.hanThanhToan() != null
                        && TimeUtil.utc(clock).isBefore(gd.hanThanhToan())) {
                    donHang.baoThanhToanThatBai(gd.orderId(), gd.userId(), gd.hanThanhToan());
                }
            }
            case GHI_LATE_PAYMENT -> ghi(gd, "success", "late_payment", chuKy, payload);
            case GHI_PAID_AFTER_CANCEL -> ghi(gd, "success", "paid_after_cancel", chuKy, payload);
            case BO_QUA_DA_XU_LY -> { }
            // Tiền đã về nhưng đơn đã qua bước chờ trả (vd khách đổi sang COD): ghi lại để shop đối soát, không đổi đơn.
            case KHONG_HOP_LE -> ghi(gd, "success", "late_payment", chuKy, payload);
        }
        return hanhDong;
    }

    private void ghi(GiaoDich gd, String trangThai, String ngoaiLe, Integer chuKy, String payload) {
        // Đã khóa giao dịch nên 0 dòng chỉ xảy ra khi khóa bị bỏ; báo lỗi để transaction hoàn tác.
        if (giaoDich.ghiKetQua(gd.id(), trangThai, ngoaiLe, chuKy, payload) == 0) {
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
        out.put("han", TimeUtil.sangVn(han));
        out.put("han_thanh_toan", OrderService.hanIso(han)); // cho đếm ngược ở trang thanh toán VNPay
        out.put("co_the_tra_lai", "pending_payment".equals(r.get("trang_thai_don")) && han != null
                && TimeUtil.utc(clock).isBefore(han));
        return out;
    }

    /** Giao dịch (đã khóa) của chính khách; của người khác thì coi như không có. */
    private GiaoDich cuaKhach(String ma, String email) {
        long userId = user(email);
        return giaoDich.khoaGiaoDich(ma).filter(g -> g.userId() == userId)
                .orElseThrow(() -> ApiException.notFound("Không có giao dịch này."));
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
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(TimeUtil.VN).toLocalDateTime();
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }

    /** Connector/J trả cột DATETIME là LocalDateTime giữ nguyên giờ lưu (UTC), không đổi múi giờ. */
    private static LocalDateTime ngay(Object v) {
        return (LocalDateTime) v;
    }
}

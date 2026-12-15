package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.repository.DonHangRepository;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.ThanhToanRepository;
import com.group6.freshfruit.repository.ThanhToanRepository.GiaoDich;
import com.group6.freshfruit.util.MaChungTu;
import com.group6.freshfruit.util.ThoiGian;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thanh toán online qua cổng giả lập (SPEC feat-dat-hang 2.5).
 * LUỒNG: customer/payment/cong-gia-lap.html, ket-qua-thanh-toan.html + js/customer/cong-gia-lap.js, ket-qua-thanh-toan.js
 *        -> ThanhToanController -> ThanhToanService -> ThanhToanRepository (payment_transactions), DonHangRepository (orders).
 * LƯU Ý KHI SỬA:
 * - Quyết định nằm ở KetQuaThanhToan.quyetDinh (thuần, có test). Cổng giả lập (giaLap) đi qua xuLy();
 *   khi nối cổng thật, IPN kiểm chữ ký trước rồi gọi cùng xuLy(), không viết đường xử lý thứ hai.
 * - Khóa: taoLink khóa đơn; xuLy khóa giao dịch + đơn. Báo lại kết quả không xử lý lần hai.
 * - Ngoại lệ `late_payment`, `paid_after_cancel` không mở lại đơn; shop xử lý ngoài hệ thống.
 * - Không còn `amount_mismatch`: cổng giả lập trả đúng `amount` của giao dịch.
 * - Thông báo đi qua DonHangService: trả xong mới báo shop có đơn mới; thất bại còn hạn chỉ báo khách.
 */
@Service
@Transactional
public class ThanhToanService {

    static final String THANH_CONG = "thanh_cong";
    static final String THAT_BAI = "that_bai";

    private final ThanhToanRepository giaoDich;
    private final DonHangRepository orders;
    private final NguoiDungRepository people;
    private final Clock clock;
    private final DonHangService donHang;

    /** `clock`: bean ở config/DongHoConfig; so với cột datetime qua ThoiGian.utc(clock). Test truyền Clock.fixed. */
    ThanhToanService(ThanhToanRepository giaoDich, DonHangRepository orders, NguoiDungRepository people, Clock clock,
            DonHangService donHang) {
        this.giaoDich = giaoDich;
        this.orders = orders;
        this.people = people;
        this.clock = clock;
        this.donHang = donHang;
    }

    /**
     * Tạo link thanh toán cho đơn online của mình đang chờ thanh toán và còn hạn.
     * Đã có giao dịch `created` còn hạn thì trả lại link đó, để một đơn chỉ có một link sống.
     */
    public Map<String, String> taoLink(long orderId, String email) {
        long userId = user(email);
        var don = giaoDich.khoaDon(orderId).filter(d -> userId == ((Number) d.get("user_id")).longValue())
                .orElseThrow(() -> LoiApiException.notFound("Không có đơn này."));
        if (!"online".equals(don.get("phuong_thuc"))) throw LoiApiException.conflict(null, "Đơn này trả khi nhận hàng (COD).");
        if (!"pending_payment".equals(don.get("trang_thai"))) throw LoiApiException.conflict(null, "Đơn không còn chờ thanh toán.");
        LocalDateTime han = ngay(don.get("han"));
        LocalDateTime now = ThoiGian.utc(clock);
        if (han == null || !now.isBefore(han)) throw LoiApiException.conflict(null, "Đơn đã quá hạn thanh toán.");

        String ma = giaoDich.giaoDichConHan(orderId, now).orElseGet(() -> {
            String moi = MaChungTu.tao("TT");
            giaoDich.taoGiaoDich(orderId, moi, (BigDecimal) don.get("tong_tien"), han);
            return moi;
        });
        return Map.of("ma_giao_dich", ma, "url", "/thanh-toan/gia-lap?ma=" + ma);
    }

    /** Cổng giả lập báo kết quả. Chỉ chủ đơn bấm được; sau đó đi chung đường với IPN. */
    public KetQuaThanhToan.HanhDong giaLap(String ma, String ketQua, String email) {
        boolean thanhCong = switch (ketQua == null ? "" : ketQua) {
            case THANH_CONG -> true;
            case THAT_BAI -> false;
            default -> throw LoiApiException.invalid("ket_qua", "Kết quả phải là thanh_cong hoặc that_bai.");
        };
        long userId = user(email);
        var gd = giaoDich.khoaGiaoDich(ma).filter(g -> g.userId() == userId)
                .orElseThrow(() -> LoiApiException.notFound("Không có giao dịch này."));
        return xuLy(gd, thanhCong, "{\"gia_lap\": true, \"ket_qua\": \"" + (thanhCong ? THANH_CONG : THAT_BAI) + "\"}");
    }

    private KetQuaThanhToan.HanhDong xuLy(GiaoDich gd, boolean thanhCong, String payload) {
        var hanhDong = KetQuaThanhToan.quyetDinh(gd.trangThaiDon(), gd.hanThanhToan(), gd.trangThaiGd(), thanhCong,
                ThoiGian.utc(clock));
        switch (hanhDong) {
            case XAC_NHAN_DON -> {
                ghi(gd, "success", null, payload);
                if (orders.xacNhanDaThanhToan(gd.orderId()) == 0) {
                    throw LoiApiException.conflict(null, "Đơn không còn chờ thanh toán, hãy tải lại.");
                }
                donHang.baoDaThanhToan(gd.orderId(), gd.userId());
            }
            case DANH_DAU_THAT_BAI -> {
                ghi(gd, "failed", null, payload);
                // Chỉ đơn còn chờ trả và còn hạn mới trả lại được (taoLink); đơn đã hủy hoặc hết hạn thì không báo.
                if ("pending_payment".equals(gd.trangThaiDon()) && gd.hanThanhToan() != null
                        && ThoiGian.utc(clock).isBefore(gd.hanThanhToan())) {
                    donHang.baoThanhToanThatBai(gd.orderId(), gd.userId(), gd.hanThanhToan());
                }
            }
            case GHI_LATE_PAYMENT -> ghi(gd, "success", "late_payment", payload);
            case GHI_PAID_AFTER_CANCEL -> ghi(gd, "success", "paid_after_cancel", payload);
            case BO_QUA_DA_XU_LY -> { }
            case KHONG_HOP_LE -> throw LoiApiException.conflict(null, "Đơn không còn chờ thanh toán.");
        }
        return hanhDong;
    }

    private void ghi(GiaoDich gd, String trangThai, String ngoaiLe, String payload) {
        // Đã khóa giao dịch nên 0 dòng chỉ xảy ra khi khóa bị bỏ; báo lỗi để transaction hoàn tác.
        if (giaoDich.ghiKetQua(gd.id(), trangThai, ngoaiLe, payload) == 0) {
            throw LoiApiException.conflict(null, "Giao dịch đã có kết quả, hãy tải lại.");
        }
    }

    /** Trang kết quả và cổng giả lập: chỉ đọc. Giờ trả ra là giờ Việt Nam. */
    @Transactional(readOnly = true)
    public Map<String, Object> ketQua(String ma, String email) {
        long userId = user(email);
        var r = giaoDich.ketQua(ma).filter(x -> userId == ((Number) x.get("user_id")).longValue())
                .orElseThrow(() -> LoiApiException.notFound("Không có giao dịch này."));
        LocalDateTime han = ngay(r.get("han"));
        var out = new LinkedHashMap<String, Object>(r);
        out.remove("user_id");
        out.put("han", ThoiGian.sangVn(han));
        out.put("han_thanh_toan", DonHangService.hanIso(han)); // cho đếm ngược ở cổng mô phỏng
        out.put("co_the_tra_lai", "pending_payment".equals(r.get("trang_thai_don")) && han != null
                && ThoiGian.utc(clock).isBefore(han));
        return out;
    }

    private long user(String email) {
        return people.userId(email).orElseThrow(() -> LoiApiException.invalid(null, "Không xác định được người dùng."));
    }

    /** Connector/J trả cột DATETIME là LocalDateTime giữ nguyên giờ lưu (UTC), không đổi múi giờ. */
    private static LocalDateTime ngay(Object v) {
        return (LocalDateTime) v;
    }
}

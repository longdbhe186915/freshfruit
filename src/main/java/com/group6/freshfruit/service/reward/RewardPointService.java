package com.group6.freshfruit.service.reward;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.reward.PointConfigRepository;
import com.group6.freshfruit.repository.reward.RewardPointRepository;
import java.util.List;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.order.OrderRepository;

/**
 * Điểm thưởng: số dư, lịch sử, tính tiền giảm từ điểm, tích điểm khi đơn hoàn tất, hoàn điểm khi hủy.
 *
 * LUỒNG: templates/customer/account/diem-thuong.html + static/js/customer/diem-thuong.js
 *        -> RewardPointController -> RewardPointService -> RewardPointRepository + PointConfigRepository.
 *        OrderService gọi tichDiemChoDon() khi đơn `completed` và hoanDiemKhiHuy() khi đơn `cancelled`.
 *
 * LƯU Ý KHI SỬA:
 * - Tích và tiêu trên TIỀN HÀNG THỰC TRẢ, không gồm phí ship: tích điểm tính từ `SUM(order_items.net_paid_snapshot)` (đã chia voucher và điểm).
 * - Trần giảm = trần % × (tiền hàng), không tính phí ship; xem SPEC.
 * - Sổ điểm không sửa được. Hoàn/thu hồi điểm chỉ ghi dòng mới (`refund_on_cancel` hoặc `adjust` âm).
 * - Tích điểm idempotent: khóa khách trước khi kiểm tra mỗi đơn chỉ có một dòng `earn`. Nếu sau này có
 *   job tự hoàn tất đơn, job đó phải gọi cùng hàm này, không tự insert.
 */
@Service
@Transactional
public class RewardPointService {

    /** Kết quả tính điểm khi khách chọn dùng điểm ở bước thanh toán. */
    public record KetQuaDiem(int diemKhaDung, int diemSuDung, BigDecimal tienGiam, int tranPhanTram, long vndMoiDiem) {}

    private final RewardPointRepository soDiem;
    private final PointConfigRepository cauHinh;
    private final com.group6.freshfruit.repository.auth.UserRepository people;
    private final com.group6.freshfruit.repository.order.OrderRepository orders;

    RewardPointService(RewardPointRepository soDiem, PointConfigRepository cauHinh,
            com.group6.freshfruit.repository.auth.UserRepository people,
            com.group6.freshfruit.repository.order.OrderRepository orders) {
        this.soDiem = soDiem;
        this.cauHinh = cauHinh;
        this.people = people;
        this.orders = orders;
    }

    /** Số dư và tổng đã tích/đã dùng cho thẻ ở trang tài khoản. */
    @Transactional(readOnly = true)
    public Map<String, Object> tomTat(long userId) {
        long shopId = people.shopId();
        var rule = cauHinh.doc(shopId);
        var tong = soDiem.tongHop(userId);
        long diemXetHang = soDiem.diemXetHang(userId);
        var hang = hangTheoDiem(rule.hangThanhVien(), diemXetHang);
        return Map.of(
                "soDu", soDiem.soDu(userId),
                "daTich", tong.get("da_tich"),
                "daDung", tong.get("da_dung"),
                "diemMoiVnd", rule.diemMoiVnd(),
                "vndMoiDiem", rule.vndMoiDiem(),
                "tranPhanTram", rule.tranPhanTram(),
                "diemXetHang", diemXetHang,
                "hangThanhVien", Map.of("ma", hang.ma(), "ten", hang.ten(), "heSo", hang.heSo()));
    }

    /** Mã hạng hiện tại; dùng bởi voucher để kiểm tra quyền lợi theo hạng. */
    @Transactional(readOnly = true)
    public String hangThanhVien(long userId) {
        var tiers = cauHinh.doc(people.shopId()).hangThanhVien();
        return hangTheoDiem(tiers, soDiem.diemXetHang(userId)).ma();
    }

    @Transactional(readOnly = true)
    public java.util.List<Map<String, Object>> lichSu(long userId) {
        return soDiem.lichSu(userId);
    }

    /** Một trang khách hoạt động để chủ shop xem số dư hoặc chọn tài khoản điều chỉnh điểm. */
    public record TrangKhachDiem(List<RewardPointRepository.KhachDiem> dong, long tong, int trang,
                                 int kichThuoc) {}

    @Transactional(readOnly = true)
    public TrangKhachDiem khachHang(String tuKhoa, int trang, int kichThuoc) {
        int size = Math.min(Math.max(kichThuoc, 1), 100);
        int page = Math.max(trang, 1);
        String query = tuKhoa == null || tuKhoa.isBlank() ? null : tuKhoa.trim();
        List<RewardPointRepository.KhachDiem> rows = soDiem.khachHang(query, size, (page - 1) * size);
        return new TrangKhachDiem(rows, soDiem.demKhachHang(query), page, size);
    }

    /** Ghi điều chỉnh điểm có dấu vào sổ bất biến; không cho trừ làm số dư âm (cộng cho khách đang âm thì được). */
    public int dieuChinhDiem(long userId, int diem) {
        if (diem == 0) throw ApiException.invalid("diem", "Số điểm điều chỉnh phải khác 0.");
        if (!soDiem.khoaKhachHoatDong(userId)) throw ApiException.notFound("Không có khách hàng đang hoạt động này.");
        int soDu = soDiem.soDu(userId);
        long soDuMoi = (long) soDu + diem;
        if (diem < 0 && soDuMoi < 0) throw ApiException.conflict("diem", "Không thể trừ nhiều hơn số điểm hiện có.");
        if (soDuMoi > Integer.MAX_VALUE) throw ApiException.invalid("diem", "Số dư điểm vượt giới hạn.");
        soDiem.ghi(userId, null, "adjust", diem);
        return (int) soDuMoi;
    }

    /** Id người dùng theo email đăng nhập; controller dùng chung một chỗ để không tự tra cứu. */
    @Transactional(readOnly = true)
    public long userId(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }

    /**
     * Tính số điểm có thể dùng và tiền giảm cho một đơn.
     * @param tienHang tiền hàng sau giảm giá voucher nhưng chưa gồm phí ship
     * @param diemMuonDung điểm khách muốn dùng; 0 nghĩa là không dùng
     * Sai số vượt số dư hay vượt trần thì KHÔNG tự cắt im lặng mà trả 400, để khách thấy mình nhập sai.
     */
    @Transactional(readOnly = true)
    public KetQuaDiem tinhDiem(long userId, BigDecimal tienHang, int diemMuonDung) {
        var rule = cauHinh.doc(people.shopId());
        int soDu = Math.max(0, soDiem.soDu(userId));
        int tranDiem = tranDiemToiDa(rule, tienHang);
        if (diemMuonDung < 0) throw ApiException.invalid("diem_su_dung", "Số điểm không hợp lệ.");
        if (diemMuonDung > soDu) throw ApiException.invalid("diem_su_dung", "Bạn chỉ còn " + soDu + " điểm.");
        if (diemMuonDung > tranDiem) {
            throw ApiException.invalid("diem_su_dung",
                    "Đơn này chỉ được dùng tối đa " + tranDiem + " điểm (" + rule.tranPhanTram() + "% giá trị hàng).");
        }
        BigDecimal tienGiam = BigDecimal.valueOf((long) diemMuonDung * rule.vndMoiDiem())
                .min(tienHang).setScale(0, RoundingMode.DOWN);
        return new KetQuaDiem(soDu, diemMuonDung, tienGiam, rule.tranPhanTram(), rule.vndMoiDiem());
    }

    /** Số điểm tối đa được dùng cho đơn: min(số dư, trần % × tiền hàng / giá trị 1 điểm). */
    public int tranDiemToiDa(PointConfigRepository.QuyTacDiem rule, BigDecimal tienHang) {
        if (tienHang == null || tienHang.signum() <= 0) return 0;
        BigDecimal tranTien = tienHang.multiply(BigDecimal.valueOf(rule.tranPhanTram()))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);
        return tranTien.divide(BigDecimal.valueOf(rule.vndMoiDiem()), 0, RoundingMode.DOWN).intValue();
    }

    /** Trần điểm của một đơn theo cấu hình hiện hành (đọc lại mỗi lần để Admin đổi là có hiệu lực ngay). */
    @Transactional(readOnly = true)
    public int tranDiemToiDa(BigDecimal tienHang) {
        return tranDiemToiDa(cauHinh.doc(people.shopId()), tienHang);
    }

    /**
     * Quy tắc điểm hiện hành cho giao diện thanh toán (tỷ lệ tích, tỷ lệ đổi, trần %).
     * Cùng một nguồn với tinhDiem() để số gợi ý ở giao diện không lệch server.
     */
    @Transactional(readOnly = true)
    public PointConfigRepository.QuyTacDiem quyTac() {
        return cauHinh.doc(people.shopId());
    }

    /**
     * Trừ điểm khi đặt đơn thành công. Gọi trong transaction của OrderService ngay sau khi insert đơn,
     * để hủy transaction thì cả đơn lẫn dòng trừ điểm cùng biến mất.
     */
    public void truDiemKhiDat(long userId, long orderId, int diemSuDung) {
        if (diemSuDung <= 0) return;
        soDiem.khoaNguoiDungChoGhi(userId);
        int soDu = soDiem.soDu(userId);
        if (soDu < diemSuDung) throw ApiException.conflict("diem_su_dung", "Số dư điểm vừa thay đổi, hãy tải lại trang.");
        soDiem.ghi(userId, orderId, "redeem", -diemSuDung);
    }

    /**
     * Cộng điểm khi đơn `completed`. Khóa khách trước khi kiểm trùng và đọc hạng hiện tại.
     * Trả số điểm đã cộng (0 nếu bỏ qua) để giao diện thông báo.
     */
    public int tichDiemChoDon(long orderId) {
        var order = orders.find(orderId).orElse(null);
        if (order == null) return 0;
        long userId = ((Number) order.get("user_id")).longValue();
        soDiem.khoaNguoiDungChoGhi(userId);
        if (orders.hasCompletedRefund(orderId)) return 0;
        if (soDiem.daCoChoDon(orderId, "earn")) return 0;
        BigDecimal tienHang = orders.netPaidTotal(orderId);
        var rule = cauHinh.doc(people.shopId());
        var hang = hangTheoDiem(rule.hangThanhVien(), soDiem.diemXetHang(userId));
        long diem = tienHang.multiply(hang.heSo())
                .divide(BigDecimal.valueOf(rule.diemMoiVnd()), 0, RoundingMode.DOWN)
                .min(BigDecimal.valueOf(Integer.MAX_VALUE)).longValue();
        if (diem <= 0) return 0;
        soDiem.ghi(userId, orderId, "earn", (int) diem);
        return (int) diem;
    }

    private static PointConfigRepository.HangDiem hangTheoDiem(
            List<PointConfigRepository.HangDiem> tiers, long points) {
        PointConfigRepository.HangDiem current = tiers.get(0);
        for (var tier : tiers) {
            if (points < tier.diemToiThieu()) break;
            current = tier;
        }
        return current;
    }

    /**
     * Hoàn điểm đã trừ khi đơn bị hủy. Idempotent theo `refund_on_cancel` của đơn.
     * Hoàn đúng bằng số đã trừ trong sổ, không tính lại từ cấu hình (cấu hình có thể đã đổi).
     */
    public void hoanDiemKhiHuy(long orderId) {
        if (soDiem.daCoChoDon(orderId, "refund_on_cancel")) return;
        int daTru = soDiem.diemDaTruCuaDon(orderId);
        if (daTru <= 0) return;
        var order = orders.find(orderId).orElse(null);
        if (order == null) return;
        long userId = ((Number) order.get("user_id")).longValue();
        soDiem.ghi(userId, orderId, "refund_on_cancel", daTru);
    }

    /**
     * Gọi sau khi hoàn hàng/hoàn tiền hoàn tất (trạng thái đơn đã đổi).
     * Thu hồi toàn bộ earn của đơn bằng adjust âm (số dư có thể âm, điểm xét hạng giảm theo).
     * Đơn bị hoàn toàn bộ (giao thất bại hoặc đã hoàn hết tiền) thì trả lại điểm khách đã dùng.
     * Hai phần chống trùng riêng. Trả số điểm earn đã thu hồi.
     */
    public int thuHoiDiemKhiHoanTat(long orderId) {
        var order = orders.find(orderId).orElse(null);
        if (order == null) return 0;
        long userId = ((Number) order.get("user_id")).longValue();
        soDiem.khoaNguoiDungChoGhi(userId);
        int daTich = soDiem.daCoChoDon(orderId, "adjust") ? 0 : soDiem.diemEarnCuaDon(orderId);
        if (daTich > 0) soDiem.ghi(userId, orderId, "adjust", -daTich);
        if ("delivery_failed".equals(order.get("trang_thai")) || "refunded_outside".equals(order.get("thanh_toan"))) {
            hoanDiemKhiHuy(orderId);
        }
        return Math.max(daTich, 0);
    }
}

package com.group6.freshfruit.service.promotion;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository;
import com.group6.freshfruit.repository.promotion.VoucherRepository.VoucherApDung;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.reward.RewardPointService;

/**
 * Voucher nhìn từ phía khách: danh sách đang phát, lưu vào kho, kiểm điều kiện và tính tiền giảm.
 *
 * LUỒNG: templates/guest/product/*.html (khối voucher công khai), customer/voucher/kho-voucher.html, checkout
 *        -> CustomerVoucherController -> VoucherService -> VoucherRepository (vouchers, customer_vouchers, orders).
 *        OrderService gọi kiemTra() và tienGiam() khi tính tạm và khi đặt đơn.
 *
 * LƯU Ý KHI SỬA:
 * - Thứ tự kiểm: còn hiệu lực → đúng người nhận → còn lượt → đơn tối thiểu. Mỗi lỗi trả 400/409 kèm field
 *   để giao diện chỉ đúng ô nhập.
 * - Lượt đã dùng đếm từ `orders.voucher_id`, chỉ đơn có cờ `counts_voucher_usage` (đơn hủy không tính);
 *   "còn lượt" là điều kiện cuối cùng vì nó đọc bảng đơn.
 * - Giảm theo % dùng `discount_value` là phần trăm, chặn trần `max_discount`; giảm cố định không vượt tiền hàng.
 * - Voucher riêng chỉ dùng được bởi đúng người nhận, kể cả khi người khác biết mã.
 */
@Service
public class VoucherService {

    /** Một voucher đã kiểm điều kiện cho đơn hiện tại, kèm số tiền giảm tính được. */
    public record VoucherDaKiem(VoucherApDung voucher, BigDecimal tienGiam) {}

    private final VoucherRepository vouchers;
    private final UserRepository people;
    private final RewardPointService points;

    public VoucherService(VoucherRepository vouchers, UserRepository people, RewardPointService points) {
        this.vouchers = vouchers;
        this.people = people;
        this.points = points;
    }

    /** Voucher công khai đang phát cho trang cửa hàng/sản phẩm và trang chủ voucher. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> dangPhat(long userId) {
        String tier = points.hangThanhVien(userId);
        return vouchers.congKhai(userId).stream()
                .filter(v -> !laBoiThuong(v) && apDungChoHang(v, tier))
                .toList();
    }

    /** Như dangPhat nhưng cho khách chưa đăng nhập: không đánh dấu đã lưu. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> dangPhatCongKhai() {
        return vouchers.congKhai(null).stream()
                .filter(v -> !laBoiThuong(v) && moiHang(v))
                .toList();
    }

    /** Voucher công khai phù hợp hạng + voucher riêng/bồi thường của khách. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> kho(long userId) {
        String tier = points.hangThanhVien(userId);
        var result = new LinkedHashMap<Long, Map<String, Object>>();
        vouchers.congKhai(userId).stream()
                .filter(v -> !laBoiThuong(v) && apDungChoHang(v, tier))
                .forEach(v -> result.put(((Number) v.get("id")).longValue(), v));
        vouchers.khoCuaKhach(userId).stream()
                .filter(v -> laBoiThuong(v) || apDungChoHang(v, tier))
                .forEach(v -> result.put(((Number) v.get("id")).longValue(), v));
        return List.copyOf(result.values());
    }

    /**
     * Lưu voucher vào kho. Chỉ lưu được voucher công khai còn hiệu lực và còn lượt:
     * lưu voucher riêng của người khác là lỗi 404 (không tiết lộ mã có tồn tại).
     */
    @Transactional
    public void luu(long userId, long voucherId) {
        var voucher = vouchers.apDungDuoc(voucherId, userId)
                .orElseThrow(() -> ApiException.notFound("Voucher không tồn tại hoặc đã hết hiệu lực."));
        kiemHang(voucher, userId);
        if (!voucher.conLuot()) throw ApiException.conflict(null, "Voucher đã hết lượt.");
        vouchers.luu(userId, voucherId);
    }

    /**
     * Kiểm voucher cho một đơn có tiền hàng `tienHang` (trước voucher, chưa gồm ship).
     * Trả null khi khách không chọn voucher.
     */
    @Transactional(readOnly = true)
    public VoucherDaKiem kiemTra(long userId, Long voucherId, BigDecimal tienHang) {
        return kiemTraNoLock(userId, voucherId, tienHang);
    }

    /** Khóa mã voucher trong transaction đặt hàng để giới hạn mỗi khách không bị vượt đồng thời. */
    @Transactional
    public void khoaChoDatHang(long voucherId) {
        vouchers.lockForUse(voucherId);
    }

    private VoucherDaKiem kiemTraNoLock(long userId, Long voucherId, BigDecimal tienHang) {
        if (voucherId == null) return null;
        var voucher = vouchers.apDungDuoc(voucherId, userId).orElseThrow(() ->
                ApiException.invalid("voucher_id", "Voucher không tồn tại, đã hết hiệu lực hoặc không dành cho bạn."));
        kiemHang(voucher, userId);
        if (!voucher.conLuot()) throw ApiException.conflict("voucher_id", "Voucher đã hết lượt sử dụng.");
        if (voucher.daDungCuaKhach() >= voucher.soLanToiDaMoiKhach()) {
            throw ApiException.conflict("voucher_id", "Bạn đã sử dụng voucher này đủ số lần cho phép.");
        }
        if (voucher.donToiThieu() != null && tienHang.compareTo(voucher.donToiThieu()) < 0) {
            throw ApiException.invalid("voucher_id",
                    "Đơn tối thiểu " + voucher.donToiThieu().setScale(0, RoundingMode.DOWN) + " đ mới dùng được mã này.");
        }
        return new VoucherDaKiem(voucher, tienGiam(voucher, tienHang));
    }

    private void kiemHang(VoucherApDung voucher, long userId) {
        if (voucher.voucherBoiThuong()) {
            if (voucher.nguoiNhanId() == null || voucher.nguoiNhanId() != userId) {
                throw ApiException.invalid("voucher_id", "Voucher bồi thường không dành cho bạn.");
            }
            return;
        }
        if (!apDungChoHang(voucher.hangDuocDung(), points.hangThanhVien(userId))) {
            throw ApiException.invalid("voucher_id", "Voucher không dành cho hạng thành viên hiện tại.");
        }
    }

    private static boolean apDungChoHang(Map<String, Object> voucher, String tier) {
        return apDungChoHang(danhSachHang(voucher), tier);
    }

    private static boolean apDungChoHang(List<String> eligibleTiers, String tier) {
        return eligibleTiers.isEmpty() || eligibleTiers.size() == VoucherRepository.HANG_THANH_VIEN.size()
                || eligibleTiers.contains(tier);
    }

    private static boolean moiHang(Map<String, Object> voucher) {
        List<String> eligibleTiers = danhSachHang(voucher);
        return eligibleTiers.isEmpty() || eligibleTiers.size() == VoucherRepository.HANG_THANH_VIEN.size();
    }

    private static List<String> danhSachHang(Map<String, Object> voucher) {
        Object value = voucher.get("hang_duoc_dung");
        if (value instanceof List<?> tiers && tiers.stream().allMatch(String.class::isInstance)) {
            return tiers.stream().map(String.class::cast).toList();
        }
        throw new IllegalStateException("Thiếu danh sách hạng trong dữ liệu voucher.");
    }

    private static boolean laBoiThuong(Map<String, Object> voucher) {
        Object value = voucher.get("voucher_boi_thuong");
        return Boolean.TRUE.equals(value) || value instanceof Number number && number.intValue() != 0;
    }

    /** Tiền giảm của voucher, không vượt tiền hàng. */
    public BigDecimal tienGiam(VoucherApDung v, BigDecimal tienHang) {
        BigDecimal giam = "percent".equals(v.loaiGiam())
                ? tienHang.multiply(v.giaTriGiam()).divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN)
                : v.giaTriGiam();
        if (v.tranGiam() != null) giam = giam.min(v.tranGiam());
        return giam.max(BigDecimal.ZERO).min(tienHang).setScale(0, RoundingMode.DOWN);
    }

    /** Mã voucher của một id, cho thông báo và hóa đơn. */
    @Transactional(readOnly = true)
    public String ma(long voucherId) {
        return vouchers.code(voucherId).orElse("");
    }

    /** Đơn vị dùng để đọc id shop duy nhất của hệ thống. */
    long shopId() {
        return people.shopId();
    }

    /** Id người dùng theo email đăng nhập; controller dùng chung một chỗ để không tự tra cứu. */
    @Transactional(readOnly = true)
    public long userId(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}

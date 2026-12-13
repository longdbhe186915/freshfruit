package com.group6.freshfruit.service;

import com.group6.freshfruit.config.LoiApiException;
import com.group6.freshfruit.dto.CapVoucherBoiThuongRequest;
import com.group6.freshfruit.dto.SuaVoucherRequest;
import com.group6.freshfruit.dto.TaoVoucherRequest;
import com.group6.freshfruit.dto.VoucherShopDto;
import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.repository.VoucherRepository;
import com.group6.freshfruit.repository.VoucherRepository.ThongKeVoucher;
import com.group6.freshfruit.util.ThoiGian;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Voucher nhìn từ phía chủ shop: danh sách có lọc, tạo, sửa, bật/tắt, thống kê và cấp voucher bồi thường.
 *
 * LUỒNG: templates/shop-owner/voucher/khuyen-mai.html + static/js/shop-owner/khuyen-mai.js
 *        -> VoucherShopController -> VoucherShopService -> VoucherRepository -> vouchers, customer_vouchers, orders.
 *
 * LƯU Ý KHI SỬA:
 * - Trạng thái là dữ liệu dẫn xuất: `scheduled` khi chưa tới giờ, `active` khi đang trong cửa sổ,
 *   `paused` khi shop tạm dừng, `ended` khi quá hạn hoặc shop kết thúc sớm. Không có job nền đổi trạng thái.
 * - Cấp voucher bồi thường BẮT BUỘC `total_quantity = 1` và phải ghi `customer_vouchers` cùng transaction,
 *   nếu không khách không thấy voucher trong kho. Cấp trùng mã cho cùng người trả 409.
 * - Không sửa được voucher `ended`; không giảm `so_luong` xuống dưới số lượt đã dùng.
 */
@Service
@Transactional
public class VoucherShopService {

    /** Trạng thái DB mà shop được sửa thông tin. */
    private static final Set<String> SUA_DUOC = Set.of("scheduled", "active", "paused");
    private static final Set<String> LOAI_GIAM = Set.of("percent", "fixed");

    private final VoucherRepository vouchers;
    private final NguoiDungRepository people;

    VoucherShopService(VoucherRepository vouchers, NguoiDungRepository people) {
        this.vouchers = vouchers;
        this.people = people;
    }

    @Transactional(readOnly = true)
    public List<VoucherShopDto> list(String trangThai, String tuKhoa) {
        long shopId = people.shopId();
        LocalDateTime now = ThoiGian.nowUtc();
        String status = blank(trangThai) ? null : trangThai.trim();
        String key = blank(tuKhoa) ? null : tuKhoa.trim();
        // Không lọc trạng thái ở SQL: trạng thái hiển thị là dữ liệu dẫn xuất (theo giờ), lọc ở Java cho khớp.
        return vouchers.cuaShop(shopId, null, key).stream()
                .map(v -> VoucherShopDto.tu(v, now))
                .filter(v -> status == null || status.equals(v.trang_thai()))
                .toList();
    }

    @Transactional(readOnly = true)
    public VoucherShopDto detail(long id) {
        return vouchers.motCuaShop(people.shopId(), id)
                .map(v -> VoucherShopDto.tu(v, ThoiGian.nowUtc()))
                .orElseThrow(() -> LoiApiException.notFound("Không có voucher này."));
    }

    /** Tạo voucher. Voucher riêng (có `nguoi_nhan_id`) luôn có số lượng 1 theo CHECK của DB. */
    public long create(TaoVoucherRequest form) {
        long shopId = people.shopId();
        String ma = form.ma().trim().toUpperCase();
        if (vouchers.findIdByCode(shopId, ma).isPresent()) {
            throw LoiApiException.conflict("ma", "Mã voucher đã tồn tại.");
        }
        kiemGiaTri(form.loai(), form.gia_tri(), form.tran_giam());
        LocalDateTime batDau = ngay(form.bat_dau(), "bat_dau");
        LocalDateTime ketThuc = ngay(form.ket_thuc(), "ket_thuc");
        if (!ketThuc.isAfter(batDau)) throw LoiApiException.invalid("ket_thuc", "Hạn dùng phải sau ngày bắt đầu.");

        Integer soLuong = form.so_luong();
        if (form.nguoi_nhan_id() != null) {
            vouchers.nguoiNhanHoatDong(form.nguoi_nhan_id()).orElseThrow(() ->
                    LoiApiException.invalid("nguoi_nhan_id", "Khách nhận voucher không tồn tại hoặc đã bị khóa."));
            soLuong = 1;
        }
        int total = soLuong == null ? 1 : soLuong;
        if (total < 1) throw LoiApiException.invalid("so_luong", "Số lượng phải từ 1 trở lên.");
        int soLanMoiKhach = form.so_lan_toi_da_moi_khach() == null ? 1 : form.so_lan_toi_da_moi_khach();
        if (soLanMoiKhach < 1 || soLanMoiKhach > 1_000_000) {
            throw LoiApiException.invalid("so_lan_toi_da_moi_khach", "Lượt dùng tối đa mỗi khách phải từ 1 đến 1.000.000.");
        }

        String trangThai = ThoiGian.nowUtc().isBefore(batDau) ? "scheduled" : "active";
        long voucherId = vouchers.insert(shopId, ma, form.ten().trim(), form.loai(), form.gia_tri(),
                form.tran_giam(), orZero(form.don_toi_thieu()), total, form.nguoi_nhan_id(),
                batDau, ketThuc, trangThai);
        vouchers.setMaxUsesPerCustomer(shopId, voucherId, soLanMoiKhach);
        return voucherId;
    }

    /** Sửa thông tin voucher; chỉ voucher chưa kết thúc. */
    public void update(long id, SuaVoucherRequest form) {
        long shopId = people.shopId();
        var hienTai = vouchers.motCuaShop(shopId, id).orElseThrow(() ->
                LoiApiException.notFound("Không có voucher này."));
        if (!SUA_DUOC.contains(hienTai.trangThai())) {
            throw LoiApiException.conflict(null, "Voucher đã kết thúc, không sửa được.");
        }
        if (form.ten() != null && form.ten().isBlank()) {
            throw LoiApiException.invalid("ten", "Tên voucher không được để trống.");
        }
        if (form.so_luong() != null && form.so_luong() < hienTai.daDung()) {
            throw LoiApiException.invalid("so_luong",
                    "Không giảm số lượng xuống dưới số lượt đã dùng (" + hienTai.daDung() + ").");
        }
        LocalDateTime ketThuc = form.ket_thuc() == null ? null
                : ThoiGian.docNgay(form.ket_thuc()).orElseThrow(() ->
                        LoiApiException.invalid("ket_thuc", "Ngày kết thúc không đúng định dạng."));
        if (ketThuc != null && !ketThuc.isAfter(hienTai.batDau())) {
            throw LoiApiException.invalid("ket_thuc", "Hạn dùng phải sau ngày bắt đầu.");
        }
        if (vouchers.update(shopId, id, form.ten() == null ? hienTai.ten() : form.ten().trim(),
                form.so_luong(), form.don_toi_thieu(), form.tran_giam(), ketThuc) == 0) {
            throw LoiApiException.conflict(null, "Voucher vừa thay đổi trạng thái, hãy tải lại.");
        }
    }

    /** Đổi trạng thái theo hành động của shop: bật, tạm dừng, kết thúc sớm. */
    public void doiTrangThai(long id, String den) {
        long shopId = people.shopId();
        var v = vouchers.motCuaShop(shopId, id).orElseThrow(() -> LoiApiException.notFound("Không có voucher này."));
        String tu = v.trangThai();
        switch (den) {
            case "active" -> {
                if ("ended".equals(tu)) throw LoiApiException.conflict(null, "Voucher đã kết thúc, không bật lại được.");
                if ("active".equals(tu)) throw LoiApiException.conflict(null, "Voucher đang hoạt động.");
                if (!v.ketThuc().isAfter(ThoiGian.nowUtc())) {
                    throw LoiApiException.conflict(null, "Hạn dùng đã qua, hãy sửa hạn dùng trước khi bật.");
                }
                // Kích hoạt sớm: dời ngày bắt đầu về hiện tại để điều kiện áp dụng của khách khớp trạng thái.
                if ("scheduled".equals(tu)) vouchers.batDauSom(shopId, id);
                if (vouchers.doiTrangThai(shopId, id, dbStatus(tu), "active") == 0) {
                    throw LoiApiException.conflict(null, "Voucher vừa thay đổi, hãy tải lại.");
                }
            }
            case "paused" -> {
                if (!"active".equals(tu) && !"scheduled".equals(tu)) {
                    throw LoiApiException.conflict(null, "Chỉ tạm dừng được voucher chưa kết thúc.");
                }
                if (vouchers.doiTrangThai(shopId, id, dbStatus(tu), "paused") == 0) {
                    throw LoiApiException.conflict(null, "Voucher vừa thay đổi, hãy tải lại.");
                }
            }
            case "ended" -> {
                if ("ended".equals(tu)) throw LoiApiException.conflict(null, "Voucher đã kết thúc.");
                if (vouchers.doiTrangThai(shopId, id, dbStatus(tu), "ended") == 0) {
                    throw LoiApiException.conflict(null, "Voucher vừa thay đổi, hãy tải lại.");
                }
            }
            default -> throw LoiApiException.invalid("trang_thai", "Trạng thái không hợp lệ.");
        }
    }

    @Transactional(readOnly = true)
    public ThongKeVoucher thongKe(long id) {
        return vouchers.thongKe(people.shopId(), id)
                .orElseThrow(() -> LoiApiException.notFound("Không có voucher này."));
    }

    /**
     * Cấp voucher bồi thường riêng. Ba việc nằm trong một transaction:
     * tạo voucher (`total_quantity = 1`, `recipient_user_id`), lưu vào `customer_vouchers`,
     * và trả id để khiếu nại ghi `compensation_voucher_id`.
     */
    public long capBoiThuong(CapVoucherBoiThuongRequest form) {
        long shopId = people.shopId();
        String ma = form.ma().trim().toUpperCase();
        if (vouchers.findIdByCode(shopId, ma).isPresent()) {
            throw LoiApiException.conflict("ma", "Mã voucher đã tồn tại.");
        }
        if (vouchers.daCapCho(shopId, ma, form.nguoi_nhan_id())) {
            throw LoiApiException.conflict("ma", "Đã cấp voucher này cho khách rồi.");
        }
        vouchers.nguoiNhanHoatDong(form.nguoi_nhan_id()).orElseThrow(() ->
                LoiApiException.invalid("nguoi_nhan_id", "Khách nhận voucher không tồn tại hoặc đã bị khóa."));
        kiemGiaTri(form.loai(), form.gia_tri(), form.tran_giam());
        LocalDateTime ketThuc = ngay(form.ket_thuc(), "ket_thuc");
        if (!ketThuc.isAfter(ThoiGian.nowUtc())) {
            throw LoiApiException.invalid("ket_thuc", "Hạn dùng phải ở tương lai.");
        }
        LocalDateTime batDau = ThoiGian.nowUtc().withNano(0);
        long voucherId = vouchers.insert(shopId, ma, form.ten().trim(), form.loai(), form.gia_tri(),
                form.tran_giam(), orZero(form.don_toi_thieu()), 1, form.nguoi_nhan_id(),
                batDau, ketThuc, "active");
        vouchers.setMaxUsesPerCustomer(shopId, voucherId, 1);
        vouchers.luu(form.nguoi_nhan_id(), voucherId);
        return voucherId;
    }

    /** Danh sách khách hoạt động để chọn người nhận voucher bồi thường. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> khach(String tuKhoa) {
        return vouchers.khachHoatDong(blank(tuKhoa) ? null : tuKhoa.trim());
    }

    /* ---------- Kiểm dữ liệu đầu vào ---------- */

    private void kiemGiaTri(String loai, BigDecimal giaTri, BigDecimal tranGiam) {
        if (!LOAI_GIAM.contains(loai)) throw LoiApiException.invalid("loai", "Loại giảm không hợp lệ.");
        if ("percent".equals(loai) && giaTri.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw LoiApiException.invalid("gia_tri", "Giảm theo phần trăm không vượt quá 100%.");
        }
        // Trần giảm chỉ có nghĩa với voucher phần trăm; gửi kèm khi giảm cố định thì bỏ qua, không báo lỗi.
        if (tranGiam != null && tranGiam.signum() <= 0) {
            throw LoiApiException.invalid("tran_giam", "Trần giảm phải lớn hơn 0.");
        }
    }

    /**
     * Đọc ngày người dùng gửi (giờ Việt Nam) và đổi sang UTC để ghi DB.
     * Ô `date` gửi `yyyy-MM-dd`, ô `datetime-local` gửi `yyyy-MM-ddTHH:mm`; cả hai đều nhận.
     */
    private static LocalDateTime ngay(String value, String field) {
        return ThoiGian.docNgay(value).orElseThrow(() ->
                LoiApiException.invalid(field, "Ngày không đúng định dạng (yyyy-MM-dd hoặc yyyy-MM-ddTHH:mm)."));
    }

    /** Trạng thái hiển thị → trạng thái lưu trong DB. Bốn nhãn hiển thị trùng tên với mã DB. */
    private static String dbStatus(String status) {
        return switch (status) {
            case "active", "paused", "scheduled", "ended" -> status;
            default -> throw LoiApiException.invalid("trang_thai", "Trạng thái không hợp lệ.");
        };
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}

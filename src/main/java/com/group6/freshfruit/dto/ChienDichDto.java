package com.group6.freshfruit.dto;

import com.group6.freshfruit.repository.ChienDichRepository.ChienDich;
import com.group6.freshfruit.repository.ChienDichRepository.SanPhamChienDich;
import com.group6.freshfruit.util.ThoiGian;
import java.util.List;

/**
 * Chiến dịch nhìn từ màn chủ shop: thời gian đổi sang giờ Việt Nam để ô `datetime-local` và nhãn hiển thị
 * không lệch 7 giờ so với lúc shop nhập (DB lưu UTC).
 *
 * `trang_thai` giữ nguyên ý định của shop (draft/active/ended); "đang chạy thật" còn phụ thuộc cửa sổ thời gian.
 */
public record ChienDichDto(
        long id,
        String ten,
        String banner,
        String mo_ta,
        String bat_dau,
        String ket_thuc,
        String trang_thai,
        int so_san_pham,
        List<SanPham> san_pham) {

    /** Sản phẩm trong chiến dịch, kèm danh mục để hiện trong ô chọn. */
    public record SanPham(long id, String ten, String ten_danh_muc, int thu_tu) {

        public static SanPham tu(SanPhamChienDich p) {
            return new SanPham(p.id(), p.ten(), p.tenDanhMuc(), p.thuTu());
        }
    }

    /** Dựng DTO danh sách: `san_pham` để trống, giao diện chỉ hiện số lượng. */
    public static ChienDichDto tu(ChienDich c) {
        return new ChienDichDto(c.id(), c.ten(), c.banner(), c.moTa(), ThoiGian.sangVn(c.batDau()),
                ThoiGian.sangVn(c.ketThuc()), c.trangThai(), c.soSanPham(), List.of());
    }

    /** Dựng DTO chi tiết kèm danh sách sản phẩm. */
    public static ChienDichDto tu(ChienDich c, List<SanPhamChienDich> sanPham) {
        return new ChienDichDto(c.id(), c.ten(), c.banner(), c.moTa(), ThoiGian.sangVn(c.batDau()),
                ThoiGian.sangVn(c.ketThuc()), c.trangThai(), c.soSanPham(),
                sanPham.stream().map(SanPham::tu).toList());
    }
}

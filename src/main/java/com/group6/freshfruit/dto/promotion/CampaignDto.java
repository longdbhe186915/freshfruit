package com.group6.freshfruit.dto.promotion;

import com.group6.freshfruit.repository.promotion.CampaignRepository.Campaign;
import com.group6.freshfruit.repository.promotion.CampaignRepository.SanPhamChienDich;
import com.group6.freshfruit.util.TimeUtil;
import java.util.List;
import com.group6.freshfruit.entity.catalog.Product;

/**
 * Chiến dịch nhìn từ màn chủ shop: thời gian đổi sang giờ Việt Nam để ô `datetime-local` và nhãn hiển thị
 * không lệch 7 giờ so với lúc shop nhập (DB lưu UTC).
 *
 * `trang_thai` giữ nguyên ý định của shop (draft/active/ended); "đang chạy thật" còn phụ thuộc cửa sổ thời gian.
 */
public record CampaignDto(
        long id,
        String ten,
        String banner,
        String mo_ta,
        String bat_dau,
        String ket_thuc,
        String trang_thai,
        int so_san_pham,
        List<Product> san_pham) {

    /** Sản phẩm trong chiến dịch, kèm danh mục để hiện trong ô chọn. */
    public record Product(long id, String ten, String ten_danh_muc, int thu_tu) {

        public static Product tu(SanPhamChienDich p) {
            return new Product(p.id(), p.ten(), p.tenDanhMuc(), p.thuTu());
        }
    }

    /** Dựng DTO danh sách: `san_pham` để trống, giao diện chỉ hiện số lượng. */
    public static CampaignDto tu(Campaign c) {
        return new CampaignDto(c.id(), c.ten(), c.banner(), c.moTa(), TimeUtil.sangVn(c.batDau()),
                TimeUtil.sangVn(c.ketThuc()), c.trangThai(), c.soSanPham(), List.of());
    }

    /** Dựng DTO chi tiết kèm danh sách sản phẩm. */
    public static CampaignDto tu(Campaign c, List<SanPhamChienDich> sanPham) {
        return new CampaignDto(c.id(), c.ten(), c.banner(), c.moTa(), TimeUtil.sangVn(c.batDau()),
                TimeUtil.sangVn(c.ketThuc()), c.trangThai(), c.soSanPham(),
                sanPham.stream().map(Product::tu).toList());
    }
}

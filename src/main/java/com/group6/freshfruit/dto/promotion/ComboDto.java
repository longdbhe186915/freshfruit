package com.group6.freshfruit.dto.promotion;

import com.group6.freshfruit.repository.promotion.ComboRepository.Combo;
import com.group6.freshfruit.repository.promotion.ComboRepository.LuaChonBienThe;
import com.group6.freshfruit.repository.promotion.ComboRepository.ThanhPhan;
import java.math.BigDecimal;
import java.util.List;

/**
 * Combo trả về cho màn chủ shop. Trường JSON snake_case theo quy ước chung của dự án
 * (xem `ShopVoucherDto`), nên giao diện đọc `v.so_thanh_phan`, `v.da_ban`...
 */
public record ComboDto(
        long id,
        String ten,
        String mo_ta,
        BigDecimal gia,
        String anh,
        String trang_thai,
        int so_thanh_phan,
        int da_ban,
        List<ThanhPhanDto> thanh_phan) {

    /** Một thành phần combo: biến thể nào, số lượng bao nhiêu trong một combo. */
    public record ThanhPhanDto(long variant_id, String sku, String ten_san_pham, BigDecimal so_luong,
            String don_vi, int so_luong_trong_combo) {

        public static ThanhPhanDto tu(ThanhPhan tp) {
            return new ThanhPhanDto(tp.variantId(), tp.sku(), tp.tenSanPham(), tp.soLuong(), tp.donVi(),
                    tp.soLuongTrongCombo());
        }
    }

    /** Một biến thể chọn được khi tạo combo. */
    public record LuaChonBienTheDto(long id, String sku, String ten_san_pham, String don_vi, BigDecimal gia) {

        public static LuaChonBienTheDto tu(LuaChonBienThe b) {
            return new LuaChonBienTheDto(b.id(), b.sku(), b.tenSanPham(), b.donVi(), b.gia());
        }
    }

    /** Dòng danh sách: không kèm thành phần (giao diện chỉ hiện số loại). */
    public static ComboDto tu(Combo c) {
        return new ComboDto(c.id(), c.ten(), c.moTa(), c.gia(), c.anh(), c.trangThai(), c.soThanhPhan(), c.daBan(), List.of());
    }

    /** Chi tiết để mở form sửa: kèm danh sách thành phần hiện tại. */
    public static ComboDto tu(Combo c, List<ThanhPhan> thanhPhan) {
        return new ComboDto(c.id(), c.ten(), c.moTa(), c.gia(), c.anh(), c.trangThai(), c.soThanhPhan(), c.daBan(),
                thanhPhan.stream().map(ThanhPhanDto::tu).toList());
    }
}

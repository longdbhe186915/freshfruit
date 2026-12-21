package com.group6.freshfruit.dto.promotion;

import com.group6.freshfruit.repository.promotion.VoucherRepository.VoucherShop;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Một voucher nhìn từ màn quản lý của shop.
 * `trang_thai` là trạng thái TÍNH LẠI theo thời gian để giao diện chỉ hiện bốn nhãn
 * "Sắp diễn ra / Đang hoạt động / Tạm dừng / Đã kết thúc", thay vì lộ mã trạng thái DB.
 */
public record ShopVoucherDto(
        long id,
        String ma,
        String ten,
        String loai,
        BigDecimal gia_tri,
        BigDecimal tran_giam,
        BigDecimal don_toi_thieu,
        int so_luong,
        int da_dung,
        int da_luu,
        int con_lai,
        Long nguoi_nhan_id,
        String nguoi_nhan,
        String bat_dau,
        String ket_thuc,
        String trang_thai,
        boolean voucher_rieng,
        List<String> hang_duoc_dung,
        boolean voucher_boi_thuong,
        int so_lan_toi_da_moi_khach,
        String ly_do_boi_thuong) {

    /**
     * Trạng thái hiển thị. Thứ tự ưu tiên: đã kết thúc → sắp diễn ra → tạm dừng → đang hoạt động.
     * Voucher `active` nhưng quá `ends_at` cũng coi là đã kết thúc, vì DB chưa có job tự đổi trạng thái.
     */
    public static ShopVoucherDto tu(VoucherShop v, LocalDateTime now) {
        String trangThai;
        if ("ended".equals(v.trangThai()) || !now.isBefore(v.ketThuc())) {
            trangThai = "ended";
        } else if (now.isBefore(v.batDau())) {
            trangThai = "scheduled";
        } else if ("paused".equals(v.trangThai())) {
            trangThai = "paused";
        } else {
            trangThai = "active";
        }
        return new ShopVoucherDto(v.id(), v.ma(), v.ten(), v.loaiGiam(), v.giaTriGiam(), v.tranGiam(),
                v.donToiThieu(), v.tongSoLuong(), v.daDung(), v.daLuu(),
                Math.max(0, v.tongSoLuong() - v.daDung()), v.nguoiNhanId(), v.nguoiNhan(),
                TimeUtil.sangVn(v.batDau()), TimeUtil.sangVn(v.ketThuc()), trangThai, v.nguoiNhanId() != null,
                v.hangDuocDung(), v.voucherBoiThuong(), v.soLanToiDaMoiKhach(), v.lyDoBoiThuong());
    }
}

package com.group6.freshfruit.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Phí giao hàng lẻ/lô (SPEC feat-dat-hang 2.8). Thuần, không đọc DB.
 * Phí = (tạm tính ≥ ngưỡng miễn phí ? 0 : phí vùng) + (đơn lô ? phụ phí lô : 0). Phụ phí lô không được miễn.
 */
final class ShippingFee {

    static final String LE = "le";
    static final String LO = "lo";

    /**
     * Một biến thể trong giỏ. Dòng SKU: `soLuongMoiPhan` = 1. Dòng combo: mỗi thành phần một dòng,
     * cùng `soLuongGio` (số combo), `soLuongMoiPhan` = số biến thể đó trong một combo.
     */
    record DongKg(int soLuongGio, int soLuongMoiPhan, BigDecimal quyCach, BigDecimal heSoKg) {
        BigDecimal kg() {
            return quyCach.multiply(heSoKg).multiply(BigDecimal.valueOf((long) soLuongGio * soLuongMoiPhan));
        }
    }

    record KetQua(String loaiDon, BigDecimal phiCoBan, BigDecimal phuPhiLo, BigDecimal conThieuDeMienPhi,
            BigDecimal tong, String giaiThich) {
    }

    private ShippingFee() {
    }

    /** Tổng khối lượng (kg) của giỏ; g đã quy về kg qua `heSoKg`. */
    static BigDecimal tongKg(List<DongKg> dong) {
        return dong.stream().map(DongKg::kg).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** `nguongMienPhi` null = không bao giờ miễn phí phí vùng. */
    static KetQua tinh(BigDecimal tamTinh, BigDecimal tongKg, BigDecimal phiVung, BigDecimal nguongMienPhi,
            BigDecimal nguongLoKg, BigDecimal phuPhiLo) {
        boolean lo = tongKg.compareTo(nguongLoKg) >= 0;
        boolean mienPhi = nguongMienPhi != null && tamTinh.compareTo(nguongMienPhi) >= 0;
        BigDecimal coBan = mienPhi ? BigDecimal.ZERO : phiVung;
        BigDecimal phu = lo ? phuPhiLo : BigDecimal.ZERO;
        BigDecimal conThieu = mienPhi || nguongMienPhi == null ? BigDecimal.ZERO : nguongMienPhi.subtract(tamTinh);

        String giaiThich;
        if (lo) {
            giaiThich = "Đơn từ " + nguongLoKg.stripTrailingZeros().toPlainString() + " kg: "
                    + (mienPhi ? "miễn phí phí vùng" : "phí vùng " + tien(coBan)) + " + phụ phí hàng lô " + tien(phu) + ".";
        } else if (mienPhi) {
            giaiThich = "Đơn lẻ: miễn phí giao hàng vì đơn từ " + tien(nguongMienPhi) + ".";
        } else {
            giaiThich = "Đơn lẻ: phí " + tien(coBan)
                    + (nguongMienPhi == null ? "." : ", miễn phí từ " + tien(nguongMienPhi) + " (còn thiếu " + tien(conThieu) + ").");
        }
        return new KetQua(lo ? LO : LE, coBan, phu, conThieu, coBan.add(phu), giaiThich);
    }

    /** "20.000 đ", cùng dạng money() ở giao diện. */
    private static String tien(BigDecimal n) {
        return String.format("%,d", n.longValue()).replace(',', '.') + " đ";
    }
}

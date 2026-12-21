package com.group6.freshfruit.service.delivery;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Phí giao hàng lẻ/lô (SPEC feat-dat-hang 2.8). Thuần, không đọc DB.
 * Phí = 15.000 đ cố định mọi vùng + (đơn lô ? phụ phí lô : 0). Không có miễn phí giao hàng (bỏ 17/12, Long):
 * khuyến mãi không làm đơn đắt hơn vì mất ngưỡng miễn phí.
 */
public final class ShippingFee {

    public static final String LE = "le";
    public static final String LO = "lo";
    /** Phí giao hàng cố định mọi đơn, mọi vùng (Long, 17/12); `delivery_zones.ship_fee` không còn đọc. */
    public static final BigDecimal PHI_CO_DINH = new BigDecimal("15000");

    /**
     * Một biến thể trong giỏ. Dòng SKU: `soLuongMoiPhan` = 1. Dòng combo: mỗi thành phần một dòng,
     * cùng `soLuongGio` (số combo), `soLuongMoiPhan` = số biến thể đó trong một combo.
     */
    public record DongKg(int soLuongGio, int soLuongMoiPhan, BigDecimal quyCach, BigDecimal heSoKg) {
        BigDecimal kg() {
            return quyCach.multiply(heSoKg).multiply(BigDecimal.valueOf((long) soLuongGio * soLuongMoiPhan));
        }
    }

    public record KetQua(String loaiDon, BigDecimal phiCoBan, BigDecimal phuPhiLo, BigDecimal tong, String giaiThich) {
    }

    private ShippingFee() {
    }

    /** Tổng khối lượng (kg) của giỏ; g đã quy về kg qua `heSoKg`. */
    public static BigDecimal tongKg(List<DongKg> dong) {
        return dong.stream().map(DongKg::kg).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Tổng kg từ các hàng SQL khoiLuongGio (so_luong_gio, so_luong_moi_phan, quy_cach, he_so_kg). */
    public static BigDecimal tongKgTuHang(List<Map<String, Object>> hang) {
        return tongKg(hang.stream().map(r -> new DongKg(((Number) r.get("so_luong_gio")).intValue(),
                ((Number) r.get("so_luong_moi_phan")).intValue(), (BigDecimal) r.get("quy_cach"), (BigDecimal) r.get("he_so_kg"))).toList());
    }

    public static KetQua tinh(BigDecimal tongKg, BigDecimal nguongLoKg, BigDecimal phuPhiLo) {
        boolean lo = tongKg.compareTo(nguongLoKg) >= 0;
        BigDecimal phu = lo ? phuPhiLo : BigDecimal.ZERO;
        String giaiThich = lo
                ? "Đơn từ " + nguongLoKg.stripTrailingZeros().toPlainString() + " kg: phí giao hàng " + tien(PHI_CO_DINH)
                        + " + phụ phí hàng lô " + tien(phu) + "."
                : "Đơn lẻ: phí giao hàng " + tien(PHI_CO_DINH) + ".";
        return new KetQua(lo ? LO : LE, PHI_CO_DINH, phu, PHI_CO_DINH.add(phu), giaiThich);
    }

    /** "15.000 đ", cùng dạng money() ở giao diện. */
    private static String tien(BigDecimal n) {
        return String.format("%,d", n.longValue()).replace(',', '.') + " đ";
    }
}

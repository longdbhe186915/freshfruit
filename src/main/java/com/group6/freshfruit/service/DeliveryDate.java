package com.group6.freshfruit.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Stream;

/**
 * Quy tắc chọn ngày giao (SPEC feat-dat-hang 2.4). Thuần, không đọc DB: test bằng giờ cố định.
 * Giờ truyền vào là giờ Việt Nam. Sức chứa ngày do OrderService kiểm riêng (cần khóa DB).
 */
final class DeliveryDate {

    /** Chọn được tới hôm nay + 7 ngày. */
    static final int SO_NGAY_TOI_DA = 7;
    /** Giao trong ngày chỉ nhận khi còn ít nhất chừng này giờ trước giờ đóng cửa. */
    static final int GIO_TRUOC_DONG_CUA = 2;

    static final String NGOAI_KHOANG = "ngoai_khoang";
    static final String CHUA_DU_NGAY_CHUAN_BI = "chua_du_ngay_chuan_bi";
    static final String QUA_GIO_HOM_NAY = "qua_gio_hom_nay";
    static final String HET_CHO = "het_cho";

    private DeliveryDate() {
    }

    /** Các ngày hiện cho khách: hôm nay tới hôm nay + 7. */
    static List<LocalDate> cacNgay(LocalDate homNay) {
        return Stream.iterate(homNay, d -> d.plusDays(1)).limit(SO_NGAY_TOI_DA + 1L).toList();
    }

    /** null = chọn được (chưa xét sức chứa); ngược lại là mã lý do. */
    static String lyDoKhongChon(LocalDate ngay, LocalDateTime bayGio, LocalTime gioDong, int soNgayChuanBi) {
        LocalDate homNay = bayGio.toLocalDate();
        if (ngay.isBefore(homNay) || ngay.isAfter(homNay.plusDays(SO_NGAY_TOI_DA))) return NGOAI_KHOANG;
        if (ngay.isBefore(homNay.plusDays(soNgayChuanBi))) return CHUA_DU_NGAY_CHUAN_BI;
        // 00:00 là hết ngày trong chế độ 24/24, không phải đầu ngày hiện tại.
        LocalDateTime hetNgay = gioDong.equals(LocalTime.MIDNIGHT)
                ? homNay.plusDays(1).atStartOfDay() : homNay.atTime(gioDong);
        if (ngay.equals(homNay) && bayGio.plusHours(GIO_TRUOC_DONG_CUA).isAfter(hetNgay)) return QUA_GIO_HOM_NAY;
        return null;
    }

    /** Câu báo lỗi cho khách theo mã lý do. */
    static String loiChoKhach(String lyDo, LocalDate ngay, LocalTime gioDong) {
        return switch (lyDo) {
            case CHUA_DU_NGAY_CHUAN_BI -> "Vùng này cần thêm thời gian chuẩn bị, chưa giao được ngày " + ngay + ".";
            case QUA_GIO_HOM_NAY -> "Đã quá giờ nhận giao trong ngày (trước " + gioDong.minusHours(GIO_TRUOC_DONG_CUA) + "). Hãy chọn ngày khác.";
            default -> "Chỉ chọn được ngày giao từ hôm nay tới " + SO_NGAY_TOI_DA + " ngày tới.";
        };
    }
}

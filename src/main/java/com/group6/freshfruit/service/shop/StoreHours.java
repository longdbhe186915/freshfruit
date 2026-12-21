package com.group6.freshfruit.service.shop;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.util.TimeUtil;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * Giờ mở và đóng cửa của shop (giờ Việt Nam). Thuần, không đọc DB, để test bằng Clock cố định.
 * Mở trong [mo, dong); riêng 00:00–00:00 là nhận đơn 24/24.
 */
public record StoreHours(LocalTime mo, LocalTime dong) {

    public static final StoreHours MAC_DINH = new StoreHours(LocalTime.of(7, 0), LocalTime.of(21, 0));
    public static final StoreHours CA_NGAY = new StoreHours(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT);
    static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT); // STRICT: "24:00" là sai, không thành 00:00

    public boolean caNgay() {
        return mo.equals(LocalTime.MIDNIGHT) && dong.equals(LocalTime.MIDNIGHT);
    }

    public boolean dangMo(Clock clock) {
        if (caNgay()) return true;
        LocalTime now = LocalTime.now(clock.withZone(TimeUtil.VN));
        return !now.isBefore(mo) && now.isBefore(dong);
    }

    /** Lần mở cửa kế tiếp tính từ bây giờ: hôm nay nếu chưa tới giờ mở, ngược lại ngày mai. */
    public LocalDateTime moLaiLuc(Clock clock) {
        LocalDateTime now = LocalDateTime.now(clock.withZone(TimeUtil.VN));
        if (caNgay()) return now;
        LocalDateTime homNay = now.toLocalDate().atTime(mo);
        return now.isBefore(homNay) ? homNay : homNay.plusDays(1);
    }

    /** Kiểm định dạng và thứ tự; riêng 00:00–00:00 cho phép nhận đơn cả ngày. */
    public static StoreHours tuChuoi(String mo, String dong) {
        LocalTime m = doc(mo, "gio_mo");
        LocalTime d = doc(dong, "gio_dong");
        var gio = new StoreHours(m, d);
        if (!gio.caNgay() && !m.isBefore(d)) throw ApiException.invalid("gio_dong", "Giờ đóng cửa phải sau giờ mở cửa.");
        return gio;
    }

    private static LocalTime doc(String raw, String field) {
        try {
            if (raw == null || raw.length() != 5) throw new DateTimeParseException("len", String.valueOf(raw), 0);
            return LocalTime.parse(raw, HH_MM);
        } catch (DateTimeParseException e) {
            throw ApiException.invalid(field, "Nhập giờ dạng HH:mm, ví dụ 07:30.");
        }
    }
}

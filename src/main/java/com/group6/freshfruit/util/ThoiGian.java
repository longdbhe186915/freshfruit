package com.group6.freshfruit.util;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * Đổi giờ giữa người dùng (Asia/Ho_Chi_Minh) và DB (UTC).
 *
 * VÌ SAO CẦN: `application.yml` đặt `connectionTimeZone=UTC`, các cột `datetime(3)` lưu giờ UTC
 * (xem `NOW(3)`, `UTC_TIMESTAMP(3)` trong các repository khác). Ô nhập trên web lại là giờ Việt Nam.
 * Nếu ghi thẳng giờ người dùng vào cột thì mọi mốc lệch 7 giờ.
 *
 * LUỒNG DÙNG: VoucherShopService, ChienDichService — đọc form → `tuVn`, ghi DB → giờ UTC,
 * so sánh "bây giờ" → `nowUtc`, trả JSON cho giao diện → `sangVn`.
 */
public final class ThoiGian {

    /** Việt Nam không có giờ mùa hè, nhưng vẫn dùng ZoneId để đúng quy ước. */
    public static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private ThoiGian() {
    }

    /** "Bây giờ" theo bean Clock (config/DongHoConfig), đổi sang UTC để ghi và so với cột datetime. */
    public static LocalDateTime utc(java.time.Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    /** "Bây giờ" theo đồng hồ DB (UTC), cùng gốc với `NOW(3)` và các cột `datetime` khác. */
    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    /**
     * Đọc chuỗi người dùng gửi (`yyyy-MM-dd` từ ô date, `yyyy-MM-ddTHH:mm` từ ô datetime-local)
     * hiểu là giờ Việt Nam, trả giờ UTC để ghi DB. Rỗng/sai định dạng trả `empty` để service báo lỗi tiếng Việt.
     */
    public static java.util.Optional<LocalDateTime> docNgay(String rawValue) {
        String raw = rawValue == null ? "" : rawValue.trim();
        LocalDateTime vn;
        try {
            if (raw.length() == 10) vn = LocalDateTime.parse(raw + "T00:00");
            else if (raw.length() >= 16) vn = LocalDateTime.parse(raw.substring(0, 16));
            else return java.util.Optional.empty();
        } catch (DateTimeParseException e) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(vn.atZone(VN).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
    }

    /**
     * Giờ UTC đọc từ DB → chuỗi giờ Việt Nam `yyyy-MM-ddTHH:mm` để ô nhập và nhãn hiển thị dùng lại được.
     * Trả chuỗi 16 ký tự; nơi nào cần hiện ngày thì cắt 10 ký tự đầu.
     */
    public static String sangVn(LocalDateTime utc) {
        if (utc == null) return null;
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(VN).toLocalDateTime().toString().substring(0, 16);
    }
}

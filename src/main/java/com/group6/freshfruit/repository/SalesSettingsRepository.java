package com.group6.freshfruit.repository;

import com.group6.freshfruit.service.StoreHours;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Giờ mở/đóng cửa trong `app_settings` (`store_open_time`, `store_close_time`, `value_text` dạng `HH:mm`).
 * LUỒNG: StoreHoursService -> SalesSettingsRepository -> app_settings.
 * LƯU Ý KHI SỬA: thiếu hoặc hỏng thì dùng mặc định 07:00–21:00 (docs/DB/database.md §10), không ném lỗi.
 */
@Repository
public class SalesSettingsRepository {

    static final String MO = "store_open_time";
    static final String DONG = "store_close_time";

    private final JdbcClient jdbc;

    SalesSettingsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public StoreHours gioMoCua(long shopId) {
        Map<String, String> v = new HashMap<>();
        jdbc.sql("SELECT setting_key, value_text FROM app_settings WHERE shop_id = ? AND setting_key IN (?, ?)")
                .params(shopId, MO, DONG)
                .query(rs -> { v.put(rs.getString(1), rs.getString(2)); });
        try {
            var gio = new StoreHours(LocalTime.parse(v.getOrDefault(MO, "07:00").trim()),
                    LocalTime.parse(v.getOrDefault(DONG, "21:00").trim()));
            return gio.caNgay() || gio.mo().isBefore(gio.dong()) ? gio : StoreHours.MAC_DINH;
        } catch (DateTimeParseException e) {
            return StoreHours.MAC_DINH;
        }
    }

    /** Ghi hai khóa; (shop_id, setting_key) là UNIQUE nên chưa có dòng thì tạo. Gọi trong transaction của service. */
    public void luuGioMoCua(long shopId, StoreHours gio) {
        ghi(shopId, MO, gio.mo().toString(), "Giờ mở cửa nhận đơn");
        ghi(shopId, DONG, gio.dong().toString(), "Giờ đóng cửa nhận đơn");
    }

    private void ghi(long shopId, String key, String value, String moTa) {
        jdbc.sql("""
                INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                VALUES (?, ?, ?, 'time', ?)
                ON DUPLICATE KEY UPDATE value_text = ?""")
                .params(shopId, key, value, moTa, value).update();
    }
}

package com.group6.freshfruit.repository.account;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Sổ địa chỉ của khách, vùng giao hàng và khung giờ giao. Tên cột kết quả trùng tên JSON màn hình đọc. */
@Repository
public class AddressRepository {

    private final JdbcClient jdbc;

    AddressRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Vùng cấp cuối (không còn vùng con đang mở) kèm phí ship đã kế thừa từ vùng cha qua view v_zone_effective. */
    public List<Map<String, Object>> zones() {
        return jdbc.sql("""
                SELECT z.zone_id AS id, z.name AS ten, z.ship_fee AS phi_ship, z.free_ship_threshold AS mien_phi_tu,
                       z.uses_time_slots AS dung_khung_gio, z.lead_time_days AS so_ngay_chuan_bi
                FROM v_zone_effective z
                WHERE z.is_active = 1
                  AND NOT EXISTS (SELECT 1 FROM delivery_zones c WHERE c.parent_id = z.zone_id AND c.is_active = 1)
                ORDER BY z.zone_id""").query().listOfRows();
    }

    public Optional<Map<String, Object>> zone(long zoneId) {
        return zones().stream().filter(z -> ((Number) z.get("id")).longValue() == zoneId).findFirst();
    }

    public List<Map<String, Object>> slots() {
        return jdbc.sql("""
                SELECT id, TIME_FORMAT(start_time, '%H:%i') AS tu, TIME_FORMAT(end_time, '%H:%i') AS den
                FROM delivery_slots WHERE is_active = 1 ORDER BY start_time""").query().listOfRows();
    }

    public List<Map<String, Object>> list(long userId) {
        return jdbc.sql("""
                SELECT a.id, a.recipient_name AS ten_nguoi_nhan, a.phone AS sdt, a.address_line AS dia_chi,
                       a.zone_id AS vung_id, z.name AS ten_vung, a.is_default AS mac_dinh
                FROM addresses a JOIN delivery_zones z ON z.id = a.zone_id
                WHERE a.user_id = ? ORDER BY a.is_default DESC, a.id""").param(userId).query().listOfRows();
    }

    public Optional<Map<String, Object>> find(long userId, long id) {
        return list(userId).stream().filter(a -> ((Number) a.get("id")).longValue() == id).findFirst();
    }

    public long count(long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM addresses WHERE user_id = ?").param(userId).query(Long.class).single();
    }

    public int maxPerUser(long shopId) {
        return jdbc.sql("SELECT fn_setting_int(?, 'max_addresses_per_user')").param(shopId).query(Integer.class).single();
    }

    public long insert(long userId, String name, String phone, String line, long zoneId) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO addresses (user_id, recipient_name, phone, address_line, zone_id) VALUES (?, ?, ?, ?, ?)")
                .params(userId, name, phone, line, zoneId).update(key);
        return key.getKey().longValue();
    }

    public int update(long userId, long id, String name, String phone, String line, long zoneId) {
        return jdbc.sql("""
                UPDATE addresses SET recipient_name = ?, phone = ?, address_line = ?, zone_id = ?
                WHERE id = ? AND user_id = ?""").params(name, phone, line, zoneId, id, userId).update();
    }

    public int delete(long userId, long id) {
        return jdbc.sql("DELETE FROM addresses WHERE id = ? AND user_id = ?").params(id, userId).update();
    }

    /** DB chỉ cho một địa chỉ mặc định mỗi người: bỏ mặc định cũ trước khi đặt mặc định mới. */
    public void setDefault(long userId, long id) {
        jdbc.sql("UPDATE addresses SET is_default = 0 WHERE user_id = ?").param(userId).update();
        jdbc.sql("UPDATE addresses SET is_default = 1 WHERE id = ? AND user_id = ?").params(id, userId).update();
    }
}

package com.group6.freshfruit.util;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Vùng giao cho DB demo mới; không thay đổi vùng/khung giờ đã được nhóm cấu hình. */
@Component
@Order(1)
@ConditionalOnProperty("freshfruit.demo-accounts")
class DemoDeliveryZones implements ApplicationRunner {
    private final JdbcClient jdbc;

    DemoDeliveryZones(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        jdbc.sql("SELECT id FROM shops WHERE is_active = 1 ORDER BY id LIMIT 1")
                .query(Long.class).optional().ifPresent(this::taoDuLieu);
    }

    void taoDuLieu(long shopId) {
        // Khóa shop để hai máy khởi động cùng lúc không tạo trùng dữ liệu mẫu.
        jdbc.sql("SELECT id FROM shops WHERE id = ? FOR UPDATE").param(shopId).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO delivery_zones
                    (shop_id, name, ship_fee, free_ship_threshold, uses_time_slots, lead_time_days)
                SELECT ?, 'Hà Nội (demo)', 25000, 500000, 1, 1
                WHERE NOT EXISTS (SELECT 1 FROM delivery_zones WHERE shop_id = ?)
                """).params(shopId, shopId).update();
        jdbc.sql("""
                INSERT INTO delivery_slots (shop_id, start_time, end_time, max_orders)
                SELECT ?, '08:00:00', '12:00:00', 20
                WHERE NOT EXISTS (SELECT 1 FROM delivery_slots WHERE shop_id = ?)
                """).params(shopId, shopId).update();
    }
}

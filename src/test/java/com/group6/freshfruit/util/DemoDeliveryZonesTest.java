package com.group6.freshfruit.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Tag("db")
class DemoDeliveryZonesTest {
    @Autowired JdbcClient jdbc;

    @Test
    void taoMotLanVaKhongMoLaiVungDaDong() {
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO shops (name, phone, address) VALUES (?, '0901234567', 'Hà Nội')")
                .param("Shop test " + UUID.randomUUID()).update(key);
        long shop = key.getKey().longValue();
        var demo = new DemoDeliveryZones(jdbc);
        demo.taoDuLieu(shop);
        demo.taoDuLieu(shop);
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM delivery_zones WHERE shop_id = ?")
                .param(shop).query(Long.class).single());
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM delivery_slots WHERE shop_id = ?")
                .param(shop).query(Long.class).single());
        assertEquals(1L, jdbc.sql("SELECT COUNT(*) FROM v_zone_effective WHERE shop_id = ? AND uses_time_slots = 1 AND ship_fee = 25000")
                .param(shop).query(Long.class).single());
        jdbc.sql("UPDATE delivery_zones SET is_active = 0 WHERE shop_id = ?").param(shop).update();
        jdbc.sql("UPDATE delivery_slots SET is_active = 0 WHERE shop_id = ?").param(shop).update();
        demo.taoDuLieu(shop);
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM delivery_zones WHERE shop_id = ? AND is_active = 1")
                .param(shop).query(Long.class).single());
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM delivery_slots WHERE shop_id = ? AND is_active = 1")
                .param(shop).query(Long.class).single());
    }
}

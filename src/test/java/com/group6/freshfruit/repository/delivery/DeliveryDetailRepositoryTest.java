package com.group6.freshfruit.repository.delivery;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;

@Tag("db")
@SpringBootTest
@Transactional
class DeliveryDetailRepositoryTest {
    @Autowired JdbcClient jdbc;
    @Autowired DeliveryRepository shipping;
    long insert(String sql, Object... args) {
        var key = new GeneratedKeyHolder();
        jdbc.sql(sql).params(args).update(key);
        return key.getKey().longValue();
    }

    @Test void readsRealItemsAndAttemptsAndRestrictsAssignedStaff() {
        long shop = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        long driver = jdbc.sql("SELECT id FROM users WHERE email='giaohang@freshfruit.test'").query(Long.class).single();
        long customer = jdbc.sql("SELECT id FROM users WHERE email='khach@freshfruit.test'").query(Long.class).single();
        long zone = jdbc.sql("SELECT id FROM delivery_zones WHERE shop_id=? ORDER BY id LIMIT 1").param(shop).query(Long.class).single();
        long variant = jdbc.sql("SELECT id FROM product_variants ORDER BY id LIMIT 1").query(Long.class).single();
        String key = UUID.randomUUID().toString().replace("-", "");
        long order = insert("""
                INSERT INTO orders (shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,
                    delivery_date,ship_fee_snapshot,status_code,payment_method_code,payment_status_code,idempotency_key)
                VALUES (?,?,?,'Test','0900000000','Test',?,CURRENT_DATE,0,'shipped_out','cod','unpaid',?)
                """, shop, "TEST-"+key, customer, zone, key);
        jdbc.sql("INSERT INTO order_items (order_id,variant_id,quantity,unit_price_snapshot,net_paid_snapshot) VALUES (?,?,2,10000,20000)")
                .params(order,variant).update();
        long shipment = shipping.insertShipment(order,"TEST-"+key);
        shipping.assign(shipment,driver);
        shipping.startAttempt(shipment,driver);
        assertEquals(1, shipping.finishAttempt(shipment,"failed","customer_absent",null,"[]","Giao lại"));
        shipping.startAttempt(shipment,driver);

        assertTrue(shipping.shipmentForStaff(shipment,driver).isPresent());
        assertTrue(shipping.shipmentForStaff(shipment,Long.MAX_VALUE).isEmpty());
        assertEquals(1,shipping.shipmentItems(shipment).size());
        assertEquals(2,shipping.attempts(shipment).size());
        assertEquals(2,((Number)shipping.attempts(shipment).getFirst().get("lan_giao")).intValue());
        assertNull(shipping.attempts(shipment).getFirst().get("ket_thuc"));
        assertTrue(shipping.attempts(shipment).getFirst().get("bat_dau").toString().endsWith("Z"));
        assertNotNull(shipping.milestones(shipment).get("phan_cong_luc"));
    }
}

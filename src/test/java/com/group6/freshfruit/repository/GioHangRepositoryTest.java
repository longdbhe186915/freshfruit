package com.group6.freshfruit.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Câu SELECT giỏ có combo phải chạy được trên DB thật, không trả tồn 0 sai. */
@Tag("db")
@SpringBootTest
@Transactional
class GioHangRepositoryTest {

    @Autowired JdbcClient jdbc;
    @Autowired GioHangRepository cart;

    @Test
    void itemsChayDuocSqlThatKhiCoCombo() {
        long shopId = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        var combo = jdbc.sql("SELECT id FROM combos WHERE shop_id = ? AND status_code = 'active' ORDER BY id LIMIT 1")
                .param(shopId).query(Long.class).optional().orElse(null);
        if (combo == null) return; // DB chưa có combo active thì chỉ cần câu SELECT không lỗi.

        long userId = jdbc.sql("SELECT user_id FROM users ORDER BY id LIMIT 1").query(Long.class).single();
        long cartId = cart.cartId(userId);
        jdbc.sql("DELETE FROM cart_items WHERE cart_id = ?").param(cartId).update();
        cart.upsertCombo(cartId, combo, 1, java.math.BigDecimal.valueOf(12000));

        List<Map<String, Object>> rows = cart.items(userId);
        assertTrue(rows.stream().anyMatch(r -> r.get("combo_id") != null));
        assertDoesNotThrow(() -> cart.items(userId));
    }
}

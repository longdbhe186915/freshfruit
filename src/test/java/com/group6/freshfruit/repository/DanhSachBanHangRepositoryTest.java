package com.group6.freshfruit.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Câu SELECT danh sách phải chạy được trên DB thật (phát hiện lỗi nối chuỗi SQL thiếu dấu cách). */
@Tag("db")
@SpringBootTest
@Transactional
class DanhSachBanHangRepositoryTest {

    @Autowired JdbcClient jdbc;
    @Autowired VoucherRepository vouchers;
    @Autowired ComboRepository combos;
    @Autowired ChienDichRepository campaigns;

    @Test
    void listVoucherComboChienDichChayDuocSqlThat() {
        long shopId = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        assertDoesNotThrow(() -> vouchers.cuaShop(shopId, null, null));
        assertDoesNotThrow(() -> combos.cuaShop(shopId, null, null));
        assertDoesNotThrow(() -> campaigns.cuaShop(shopId, null, null));
    }
}

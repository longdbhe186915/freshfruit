package com.group6.freshfruit.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
class SalesListRepositoryTest {

    @Autowired JdbcClient jdbc;
    @Autowired VoucherRepository vouchers;
    @Autowired ComboRepository combos;
    @Autowired CampaignRepository campaigns;

    @Test
    void listVoucherComboChienDichChayDuocSqlThat() {
        long shopId = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        assertDoesNotThrow(() -> vouchers.cuaShop(shopId, null, null));
        assertDoesNotThrow(() -> combos.cuaShop(shopId, null, null));
        assertDoesNotThrow(() -> campaigns.cuaShop(shopId, null, null));
    }

    @Test
    void voucherCongKhaiVanHienSauKhiCoKhachLuuVaKhachKhacVanLuuDuoc() {
        long shopId = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        List<Long> userIds = jdbc.sql("SELECT id FROM users WHERE status_code = 'active' ORDER BY id LIMIT 2")
                .query(Long.class).list();
        assertTrue(userIds.size() >= 2, "Cần ít nhất 2 tài khoản hoạt động để kiểm tra voucher");
        long userA = userIds.get(0);
        long userB = userIds.get(1);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        long publicId = vouchers.insert(shopId, "TESTPUB" + System.nanoTime(), "Voucher công khai test",
                "fixed", new BigDecimal("15000"), null, BigDecimal.ZERO, 10, null,
                now.minusHours(1), now.plusDays(2), "active");
        vouchers.luu(userA, publicId);
        vouchers.setMaxUsesPerCustomer(shopId, publicId, 2);

        var walletRow = vouchers.khoCuaKhach(userA).stream()
                .filter(r -> ((Number) r.get("id")).longValue() == publicId).findFirst().orElseThrow();
        assertEquals(0, ((Number) walletRow.get("da_dung_cua_toi")).intValue());
        assertEquals(2, ((Number) walletRow.get("so_lan_toi_da_moi_khach")).intValue());

        long privateId = vouchers.insert(shopId, "TESTPRIV" + System.nanoTime(), "Voucher riêng test",
                "fixed", new BigDecimal("20000"), null, BigDecimal.ZERO, 1, userA,
                now.minusHours(1), now.plusDays(2), "active");

        var guestRows = vouchers.congKhai(null);
        assertTrue(guestRows.stream().anyMatch(r -> ((Number) r.get("id")).longValue() == publicId));
        assertFalse(guestRows.stream().anyMatch(r -> ((Number) r.get("id")).longValue() == privateId));

        var userARows = vouchers.congKhai(userA);
        var pubForA = userARows.stream().filter(r -> ((Number) r.get("id")).longValue() == publicId).findFirst().orElseThrow();
        assertEquals(1, ((Number) pubForA.get("da_luu")).intValue());
        assertFalse(userARows.stream().anyMatch(r -> ((Number) r.get("id")).longValue() == privateId));

        var userBRows = vouchers.congKhai(userB);
        var pubForB = userBRows.stream().filter(r -> ((Number) r.get("id")).longValue() == publicId).findFirst().orElseThrow();
        assertEquals(0, ((Number) pubForB.get("da_luu")).intValue());

        assertTrue(vouchers.apDungDuoc(publicId, userB).isPresent());
        assertTrue(vouchers.apDungDuoc(privateId, userB).isEmpty());
    }
}

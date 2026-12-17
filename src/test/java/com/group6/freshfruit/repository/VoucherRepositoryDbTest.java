package com.group6.freshfruit.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.group6.freshfruit.FreshFruitApplication;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Lượt dùng voucher trên MySQL thật: voucher đặt lịch tới giờ thì khách dùng được, đơn hủy trả lại lượt. Tự hoàn tác. */
@Tag("db")
@SpringBootTest(classes = VoucherRepositoryDbTest.Config.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.sql.init.mode=never", "spring.jpa.hibernate.ddl-auto=none"})
@Transactional
class VoucherRepositoryDbTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @AutoConfigurationPackage(basePackageClasses = FreshFruitApplication.class)
    @Import({VoucherRepository.class, OrderRepository.class})
    static class Config {}

    @Autowired JdbcClient jdbc;
    @Autowired VoucherRepository vouchers;
    @Autowired OrderRepository orders;

    @Test
    void voucherDatLichToiGioThiKhachThayVaDungDuoc() {
        long shop = shop();
        long khach = khach();
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        // Tạo lúc chưa tới giờ nên DB ghi `scheduled`; không có job nào đổi sang `active`.
        long id = vouchers.insert(shop, ma(), "Đặt lịch", "fixed", BigDecimal.valueOf(10000), null, BigDecimal.ZERO,
                5, null, now.minusHours(1), now.plusDays(1), "scheduled");

        assertTrue(vouchers.apDungDuoc(id, khach).isPresent());
        assertTrue(vouchers.congKhai(khach).stream().anyMatch(v -> ((Number) v.get("id")).longValue() == id));
    }

    @Test
    void voucherDatLichChuaToiGioThiKhachChuaDungDuoc() {
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        long id = vouchers.insert(shop(), ma(), "Chưa tới giờ", "fixed", BigDecimal.valueOf(10000), null,
                BigDecimal.ZERO, 5, null, now.plusHours(1), now.plusDays(1), "scheduled");

        assertTrue(vouchers.apDungDuoc(id, khach()).isEmpty());
    }

    @Test
    void donHuyKhongTinhLuotDungVaTienGiam() {
        long shop = shop();
        long khach = khach();
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        long id = vouchers.insert(shop, ma(), "Đơn hủy", "fixed", BigDecimal.valueOf(10000), null, BigDecimal.ZERO,
                1, null, now.minusHours(1), now.plusDays(1), "active");
        long don = orders.insertOrder(shop, "T" + UUID.randomUUID().toString().substring(0, 12), khach,
                Map.of("ten_nguoi_nhan", "Test", "sdt", "0900000000", "dia_chi", "Test"), zone(), now.toLocalDate(),
                BigDecimal.ZERO, "online", "pending_payment", now.minusMinutes(1), UUID.randomUUID().toString(),
                id, BigDecimal.valueOf(10000), 0, BigDecimal.ZERO);

        var dangGiu = vouchers.thongKe(shop, id).orElseThrow();
        assertEquals(1, dangGiu.da_dung());
        assertEquals(0, dangGiu.con_lai());
        assertEquals(0, BigDecimal.valueOf(10000).compareTo(dangGiu.tong_giam()));

        assertEquals(1, orders.cancelOverdue(don, now));

        var sauHuy = vouchers.thongKe(shop, id).orElseThrow();
        assertEquals(0, sauHuy.da_dung());
        assertEquals(1, sauHuy.con_lai());
        assertEquals(0, BigDecimal.ZERO.compareTo(sauHuy.tong_giam()));
        var apDung = vouchers.apDungDuoc(id, khach).orElseThrow();
        assertTrue(apDung.conLuot());
        assertEquals(0, apDung.daDungCuaKhach());
    }

    private long shop() {
        return jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
    }

    private long khach() {
        Optional<Long> id = jdbc.sql("""
                        SELECT u.id FROM users u JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
                        WHERE r.code = 'customer' AND u.status_code = 'active' ORDER BY u.id LIMIT 1""")
                .query(Long.class).optional();
        assumeTrue(id.isPresent(), "Cần ít nhất một khách đang hoạt động.");
        return id.get();
    }

    private long zone() {
        Optional<Long> id = jdbc.sql("SELECT id FROM delivery_zones ORDER BY id LIMIT 1").query(Long.class).optional();
        assumeTrue(id.isPresent(), "Cần ít nhất một khu giao hàng.");
        return id.get();
    }

    private static String ma() {
        return "TEST" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}

package com.group6.freshfruit.repository.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.group6.freshfruit.repository.order.OrderRepository;

/** Điểm xét hạng trên MySQL thật: điểm thu hồi do hoàn đơn làm giảm hạng, các giao dịch khác không. Tự hoàn tác. */
@Tag("db")
@SpringBootTest(classes = RewardPointRepositoryDbTest.Config.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.sql.init.mode=never", "spring.jpa.hibernate.ddl-auto=none"})
@Transactional
class RewardPointRepositoryDbTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @AutoConfigurationPackage(basePackageClasses = FreshFruitApplication.class)
    @Import({RewardPointRepository.class, OrderRepository.class})
    static class Config {}

    @Autowired JdbcClient jdbc;
    @Autowired RewardPointRepository soDiem;
    @Autowired OrderRepository orders;

    @Test
    void diemThuHoiDoHoanDonTruKhoiDiemXetHang() {
        long khach = khach();
        long truoc = soDiem.diemXetHang(khach);
        long don = datDon(khach);

        soDiem.ghi(khach, don, "earn", 300);
        assertEquals(truoc + 300, soDiem.diemXetHang(khach));

        // Tiêu điểm, hoàn điểm khi hủy và điều chỉnh thủ công không đổi hạng.
        soDiem.ghi(khach, don, "redeem", -100);
        soDiem.ghi(khach, don, "refund_on_cancel", 100);
        soDiem.ghi(khach, null, "adjust", -50);
        soDiem.ghi(khach, null, "adjust", 70);
        assertEquals(truoc + 300, soDiem.diemXetHang(khach));

        soDiem.ghi(khach, don, "adjust", -300);
        assertEquals(truoc, soDiem.diemXetHang(khach));
    }

    private long datDon(long khach) {
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        long shop = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        return orders.insertOrder(shop, "T" + UUID.randomUUID().toString().substring(0, 12), khach,
                Map.of("ten_nguoi_nhan", "Test", "sdt", "0900000000", "dia_chi", "Test"), zone(), now.toLocalDate(),
                BigDecimal.ZERO, "online", "pending_payment", now.minusMinutes(1), UUID.randomUUID().toString(),
                null, BigDecimal.ZERO, 0, BigDecimal.ZERO);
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
}

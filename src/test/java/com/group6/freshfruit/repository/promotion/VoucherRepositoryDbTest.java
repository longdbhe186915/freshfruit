package com.group6.freshfruit.repository.promotion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.group6.freshfruit.FreshFruitApplication;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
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
        // Trang thanh toán lọc theo status_code nên server phải trả trạng thái theo giờ, không phải giá trị DB.
        assertEquals("active", dong(vouchers.congKhai(khach), id).get("status_code"));
    }

    @Test
    void voucherQuaHanTrongKhoHienDaKetThuc() {
        long khach = khach();
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        // DB vẫn ghi `active` sau khi hết hạn vì không có job đổi trạng thái.
        long id = vouchers.insert(shop(), ma(), "Quá hạn", "fixed", BigDecimal.valueOf(10000), null, BigDecimal.ZERO,
                5, null, now.minusDays(2), now.minusHours(1), "active");
        vouchers.luu(khach, id);

        assertEquals("ended", dong(vouchers.khoCuaKhach(khach), id).get("status_code"));
    }

    @Test
    void khachDungHetLuotThiKhongConLuotChoToiDenKhiHuyDon() {
        long shop = shop();
        long khach = khach();
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        // Số lượng chung còn nhiều; mỗi khách mặc định chỉ được dùng 1 lần.
        long id = vouchers.insert(shop, ma(), "Mỗi khách 1 lần", "fixed", BigDecimal.valueOf(10000), null,
                BigDecimal.ZERO, 5, null, now.minusHours(1), now.plusDays(1), "active");
        vouchers.luu(khach, id);
        assertTrue(conLuot(dong(vouchers.congKhai(khach), id)));

        long don = datDon(shop, khach, id, now);
        assertFalse(conLuot(dong(vouchers.congKhai(khach), id)));
        assertFalse(conLuot(dong(vouchers.khoCuaKhach(khach), id)));
        assertTrue(conLuot(dong(vouchers.congKhai(null), id)), "Khách chưa đăng nhập không bị tính lượt của người khác.");

        assertEquals(1, orders.cancelOverdue(don, now));
        assertTrue(conLuot(dong(vouchers.khoCuaKhach(khach), id)));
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
        long don = datDon(shop, khach, id, now);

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

    @Test
    void voucherCongKhaiCoNguoiLuuVanLaCongKhai() {
        long shop = shop();
        long khach = khach();
        long nguoiKhac = nguoiKhac(khach);
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        // Số lượng 1 và đúng một người đã lưu: trước đây bị đoán là voucher riêng của người lưu đầu tiên.
        long id = vouchers.insert(shop, ma(), "Công khai 1 lượt", "fixed", BigDecimal.valueOf(10000), null,
                BigDecimal.ZERO, 1, null, now.minusHours(1), now.plusDays(1), "active");
        vouchers.luu(nguoiKhac, id);

        var shopThay = vouchers.motCuaShop(shop, id).orElseThrow();
        assertNull(shopThay.nguoiNhanId());
        assertNull(shopThay.nguoiNhan());
        assertTrue(vouchers.apDungDuoc(id, khach).isPresent());
        dong(vouchers.congKhai(khach), id);
    }

    @Test
    void voucherRiengChiNguoiNhanThayVaDung() {
        long shop = shop();
        long khach = khach();
        long nguoiKhac = nguoiKhac(khach);
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        long id = vouchers.insert(shop, ma(), "Riêng", "fixed", BigDecimal.valueOf(10000), null, BigDecimal.ZERO,
                1, khach, now.minusHours(1), now.plusDays(1), "active");

        assertEquals(khach, vouchers.motCuaShop(shop, id).orElseThrow().nguoiNhanId());
        assertEquals(1, ((Number) dong(vouchers.khoCuaKhach(khach), id).get("voucher_rieng")).intValue());
        assertTrue(vouchers.apDungDuoc(id, khach).isPresent());
        assertTrue(vouchers.apDungDuoc(id, nguoiKhac).isEmpty());
        assertTrue(vouchers.congKhai(nguoiKhac).stream().noneMatch(v -> ((Number) v.get("id")).longValue() == id));
    }

    @Test
    void suaLuotMoiKhachVaLuuLyDoBoiThuong() {
        long shop = shop();
        LocalDateTime now = TimeUtil.nowUtc().withNano(0);
        long id = vouchers.insert(shop, ma(), "Giới hạn", "fixed", BigDecimal.valueOf(10000), null, BigDecimal.ZERO,
                5, null, now.minusHours(1), now.plusDays(1), "active");
        vouchers.setMaxUsesPerCustomer(shop, id, 1);
        vouchers.setMaxUsesPerCustomer(shop, id, 3); // sửa lần hai phải ghi đè, không lỗi trùng khóa
        vouchers.setCompensationReason(shop, id, "Giao trễ đơn DH123");

        var v = vouchers.motCuaShop(shop, id).orElseThrow();
        assertEquals(3, v.soLanToiDaMoiKhach());
        assertEquals("Giao trễ đơn DH123", v.lyDoBoiThuong());
        assertEquals(3, vouchers.apDungDuoc(id, khach()).orElseThrow().soLanToiDaMoiKhach());
    }

    private long nguoiKhac(long khach) {
        Optional<Long> id = jdbc.sql("SELECT id FROM users WHERE id <> ? AND status_code = 'active' ORDER BY id LIMIT 1")
                .param(khach).query(Long.class).optional();
        assumeTrue(id.isPresent(), "Cần thêm một người dùng khác.");
        return id.get();
    }

    /** Đơn online quá hạn thanh toán, dùng voucher giảm 10.000 đ; hủy được bằng cancelOverdue(don, now). */
    private long datDon(long shop, long khach, long voucherId, LocalDateTime now) {
        return orders.insertOrder(shop, "T" + UUID.randomUUID().toString().substring(0, 12), khach,
                Map.of("ten_nguoi_nhan", "Test", "sdt", "0900000000", "dia_chi", "Test"), zone(), now.toLocalDate(),
                BigDecimal.ZERO, "online", "pending_payment", now.minusMinutes(1), UUID.randomUUID().toString(),
                voucherId, BigDecimal.valueOf(10000), 0, BigDecimal.ZERO);
    }

    private static Map<String, Object> dong(List<Map<String, Object>> rows, long id) {
        return rows.stream().filter(v -> ((Number) v.get("id")).longValue() == id).findFirst()
                .orElseThrow(() -> new AssertionError("Không thấy voucher " + id));
    }

    /** MySQL trả biểu thức so sánh dạng số 0/1. */
    private static boolean conLuot(Map<String, Object> row) {
        return ((Number) row.get("con_luot_cua_toi")).intValue() != 0;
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

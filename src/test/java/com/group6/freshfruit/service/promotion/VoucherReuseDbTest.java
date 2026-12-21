package com.group6.freshfruit.service.promotion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.order.OrderService;

/**
 * Voucher mỗi khách 1 lượt (mặc định khi không có `voucher_max_uses_per_customer_{id}`, tổng 10): đơn đã hủy hoặc bị từ chối trả lại lượt, đơn còn hiệu lực thì vẫn chặn.
 * Chạy trên DB thật, tự hoàn tác. Kiểm qua VoucherService.kiemTra, chính hàm OrderService.place gọi khi đặt đơn.
 */
@SpringBootTest
@Tag("db")
@Transactional
class VoucherReuseDbTest {

    static final String OWNER = "shopowner@freshfruit.test";
    static final String LOI_DA_DUNG = "Bạn đã sử dụng voucher này đủ số lần cho phép.";
    static final BigDecimal TIEN_HANG = new BigDecimal("200000");

    @Autowired JdbcClient db;
    @Autowired UserRepository users;
    @Autowired VoucherService vouchers;
    @Autowired OrderService orders;

    String email;
    long khach;
    long voucher;

    @BeforeEach
    void setUp() {
        email = UUID.randomUUID() + "@example.test";
        khach = khachMoi(email);
        long shop = n("SELECT id FROM shops ORDER BY id LIMIT 1");
        voucher = insert("""
                INSERT INTO vouchers(shop_id, code, name, discount_type_code, discount_value, min_order_value, total_quantity,
                    starts_at, ends_at, status_code)
                VALUES (?, ?, 'Voucher test', 'fixed', 10000, 0, 10,
                    TIMESTAMPADD(DAY, -1, UTC_TIMESTAMP(3)), TIMESTAMPADD(DAY, 1, UTC_TIMESTAMP(3)), 'active')""",
                shop, "T" + UUID.randomUUID().toString().substring(0, 8));
    }

    @Test
    void donConHieuLucVanChanLanDungThuHai() {
        donDungVoucher();
        var loi = assertThrows(ApiException.class, () -> vouchers.kiemTra(khach, voucher, TIEN_HANG));
        assertEquals(LOI_DA_DUNG, loi.getMessage());
    }

    @Test
    void khachHuyDonThiDungLaiDuoc() {
        long don = donDungVoucher();
        orders.cancel(don, "Đặt nhầm", email);
        assertEquals("cancelled", trangThai(don));
        var lai = assertDoesNotThrow(() -> vouchers.kiemTra(khach, voucher, TIEN_HANG));
        assertEquals(0, new BigDecimal("10000").compareTo(lai.tienGiam()));
    }

    @Test
    void shopTuChoiDonThiDungLaiDuoc() {
        long don = donDungVoucher();
        orders.reject(don, "Hết hàng đạt chuẩn", OWNER);
        assertEquals("rejected", trangThai(don));
        assertDoesNotThrow(() -> vouchers.kiemTra(khach, voucher, TIEN_HANG));
    }

    @Test
    void voucherTong1LuotKhachAHuyThiKhachBDungDuoc() {
        // Chỉ câu đếm tổng lượt (da_dung) chặn ca này: B chưa từng dùng nên câu đếm lượt mỗi khách không liên quan.
        db.sql("UPDATE vouchers SET total_quantity = 1 WHERE id = ?").param(voucher).update();
        long khachB = khachMoi(UUID.randomUUID() + "@example.test");
        long don = donDungVoucher();
        var loi = assertThrows(ApiException.class, () -> vouchers.kiemTra(khachB, voucher, TIEN_HANG));
        assertEquals("Voucher đã hết lượt sử dụng.", loi.getMessage());
        orders.cancel(don, "Đặt nhầm", email);
        assertDoesNotThrow(() -> vouchers.kiemTra(khachB, voucher, TIEN_HANG));
    }

    private long khachMoi(String mail) {
        long id = users.insertUser(null, "Khách voucher", mail, "09" + ThreadLocalRandom.current().nextInt(10000000, 100000000),
                UUID.randomUUID().toString());
        users.addRole(id, "customer");
        return id;
    }

    /** Đơn COD chờ xác nhận của khách, đã ghi voucher (như place ghi lúc INSERT). */
    private long donDungVoucher() {
        String key = UUID.randomUUID().toString().replace("-", "");
        long shop = n("SELECT id FROM shops ORDER BY id LIMIT 1");
        long zone = n("SELECT id FROM delivery_zones WHERE shop_id = ? ORDER BY id LIMIT 1", shop);
        long sku = n("SELECT id FROM product_variants ORDER BY id LIMIT 1");
        long don = insert("""
                INSERT INTO orders(shop_id, order_no, user_id, ship_to_name, ship_to_phone, ship_to_line, zone_id, delivery_date,
                    ship_fee_snapshot, voucher_id, voucher_discount, status_code, payment_method_code, payment_status_code, idempotency_key)
                VALUES (?, ?, ?, 'Khách Test', '0900000099', 'Địa chỉ Test', ?, CURRENT_DATE, 15000, ?, 10000,
                    'pending_confirm', 'cod', 'unpaid', ?)""",
                shop, "TEST-VC-" + key.substring(0, 12), khach, zone, voucher, key);
        insert("INSERT INTO order_items(order_id, variant_id, quantity, unit_price_snapshot, net_paid_snapshot) VALUES (?, ?, 4, 50000, 190000)",
                don, sku);
        return don;
    }

    private String trangThai(long don) {
        return db.sql("SELECT status_code FROM orders WHERE id = ?").param(don).query(String.class).single();
    }

    private long n(String sql, Object... args) {
        return db.sql(sql).params(args).query(Long.class).single();
    }

    private long insert(String sql, Object... args) {
        var key = new GeneratedKeyHolder();
        db.sql(sql).params(args).update(key);
        return key.getKey().longValue();
    }
}

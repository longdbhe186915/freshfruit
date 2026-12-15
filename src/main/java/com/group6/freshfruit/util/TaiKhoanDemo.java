package com.group6.freshfruit.util;

import com.group6.freshfruit.repository.NguoiDungRepository;
import com.group6.freshfruit.service.XacThucService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tài khoản mẫu cho từng actor, tạo lúc khởi động nếu chưa có.
 * CHỈ dùng khi phát triển: tắt bằng biến môi trường DEMO_ACCOUNTS=false trước khi triển khai.
 * Đăng nhập bằng số điện thoại hoặc email dưới đây, mật khẩu chung là PASSWORD.
 */
@Component
@Order(0) // tạo tài khoản trước, dữ liệu mẫu khác cần người thực hiện
@ConditionalOnProperty("freshfruit.demo-accounts")
class TaiKhoanDemo implements ApplicationRunner {

    private static final String PASSWORD = "FreshFruit@123";
    private static final Logger log = LoggerFactory.getLogger(TaiKhoanDemo.class);

    /** vai trò trong DB, số điện thoại, email, họ tên */
    private static final String[][] ACCOUNTS = {
        {"admin", "0900000001", "admin@freshfruit.test", "Admin Mẫu"},
        {"shop_owner", "0900000002", "shopowner@freshfruit.test", "Chủ Shop Mẫu"},
        {"staff", "0900000003", "staff@freshfruit.test", "Nhân Viên Mẫu"},
        {"delivery_staff", "0900000004", "giaohang@freshfruit.test", "Giao Hàng Mẫu"},
        {"customer", "0900000005", "khach@freshfruit.test", "Khách Mẫu"},
        {"farm_owner", "0900000006", "farmowner@freshfruit.test", "Chủ Trang Trại Mẫu"},
        {"field_staff", "0900000007", "fieldstaff@freshfruit.test", "Nhân Viên Hiện Trường Mẫu"},
    };

    private final NguoiDungRepository users;
    private final XacThucService auth;
    private final JdbcClient jdbc;

    TaiKhoanDemo(NguoiDungRepository users, XacThucService auth, JdbcClient jdbc) {
        this.users = users;
        this.auth = auth;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Role demo mới chưa có màn quản lý riêng; không gán thêm quyền shop_owner/admin.
        jdbc.sql("""
                INSERT INTO roles (code, name) VALUES ('farm_owner', 'Chủ trang trại')
                ON DUPLICATE KEY UPDATE code = roles.code
                """).update();
        for (String[] a : ACCOUNTS) {
            if (users.existsByPhone(a[1]) || users.existsByEmail(a[2])) continue;
            Long shopId = a[0].equals("customer") ? null : users.defaultShopId();
            auth.create(shopId, a[3], a[2], a[1], PASSWORD, a[0]);
            log.info("Đã tạo tài khoản mẫu {} ({})", a[2], a[0]);
        }
    }
}

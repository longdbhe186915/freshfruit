package com.group6.freshfruit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/** Khách chỉ xem được trang chủ và sản phẩm, còn lại phải đăng nhập. Mỗi khu vực URL chỉ mở cho vai trò của actor đó.
 *
 * LƯU Ý KHI SỬA:
 * - Thứ tự requestMatchers quan trọng: Spring lấy luật khớp ĐẦU TIÊN. Luật cụ thể (vd POST /api/quan-tri/phieu-mua cho nhân viên kho) phải đứng trước luật chung /api/quan-tri/** chỉ cho chủ shop.
 * - Nhóm API quản trị TÀI KHOẢN (`/api/quan-tri/nguoi-dung/**`, `/api/quan-tri/tai-khoan-shop`, `/api/quan-tri/vai-tro`)
 *   chỉ dành cho ADMIN và PHẢI đứng trước `GET /api/quan-tri/**` (luật đó chỉ cho SHOP_OWNER/STAFF).
 * - Thêm API mới thì thêm test vào QuyenApiDonHangTest. Không tắt CSRF.
 * - `maximumSessions(-1)` + bean `SessionRegistry` là điều kiện để Admin khóa tài khoản thu hồi được phiên đang mở.
 */
@Configuration
public class BaoMatConfig {

    /** Khu vực API quản trị tài khoản, dùng chung cho matcher và test. */
    static final String[] ADMIN_ACCOUNT_APIS = {
            "/api/quan-tri/nguoi-dung", "/api/quan-tri/nguoi-dung/**",
            "/api/quan-tri/tai-khoan-shop", "/api/quan-tri/vai-tro"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessions) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // PUBLIC ENDPOINT: đăng nhập, đăng ký, quên mật khẩu và tài nguyên tĩnh của các trang đó.
                .requestMatchers("/dang-nhap", "/dang-ky", "/quen-mat-khau", "/xac-nhan-otp", "/xac-nhan-otp/gui-lai",
                                 "/api/quen-mat-khau/**",
                                 "/css/**", "/js/**", "/images/**", "/uploads/**", "/error").permitAll()
                // PUBLIC ENDPOINT: khách chưa đăng nhập được xem trang chủ và sản phẩm.
                .requestMatchers(HttpMethod.GET, "/truy-xuat/*", "/api/truy-xuat/*", "/", "/san-pham", "/san-pham/*", "/api/san-pham",
                                 "/api/san-pham/*", "/api/voucher/cong-khai", "/api/combo/cong-khai").permitAll()
                // Quản trị tài khoản: chỉ Admin. Đứng trước luật GET /api/quan-tri/** bên dưới.
                .requestMatchers(ADMIN_ACCOUNT_APIS).hasRole("ADMIN")
                // Số dư thành viên chỉ Shop Owner; không để Staff đọc qua luật GET quản trị chung.
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/diem/**").hasRole("SHOP_OWNER")
                // API quản lý danh mục: Staff chỉ đọc, ghi là việc của Shop Owner.
                // Canh tác (module Farm Owner / Field Staff). Đứng trước các luật chung /api/quan-tri/**.
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/loai-cay").hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF", "FARM_OWNER")
                .requestMatchers("/api/quan-tri/nha-kinh/**", "/api/quan-tri/giong-cay/**", "/api/quan-tri/quy-trinh-canh-tac/**", "/api/quan-tri/lo/*/qr").hasRole("FARM_OWNER")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/mua-vu/**", "/api/quan-tri/su-co/**", "/api/quan-tri/de-xuat-thu-hoach/**").hasAnyRole("FARM_OWNER", "FIELD_STAFF")
                .requestMatchers(HttpMethod.POST, "/api/quan-tri/mua-vu/*/nhat-ky", "/api/quan-tri/mua-vu/*/tinh-trang", "/api/quan-tri/mua-vu/*/su-co", "/api/quan-tri/mua-vu/*/de-xuat-thu-hoach", "/api/quan-tri/mua-vu/*/thu-hoach", "/api/quan-tri/lo/*/ban-giao",
                        "/api/quan-tri/ban-giao/*/nhan-kho")
                    .hasRole("FIELD_STAFF")
                .requestMatchers(HttpMethod.PATCH, "/api/quan-tri/su-co/*/xu-ly").hasRole("FIELD_STAFF")
                .requestMatchers("/api/quan-tri/mua-vu/**", "/api/quan-tri/su-co/**", "/api/quan-tri/de-xuat-thu-hoach/**").hasRole("FARM_OWNER")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/lo-thu-hoach/**").hasAnyRole("FARM_OWNER", "FIELD_STAFF")
                .requestMatchers("/api/tep").hasAnyRole("FARM_OWNER", "FIELD_STAFF")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/**").hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")
                // Kho: nhân viên lập phiếu mua, kiểm chất lượng và lập phiếu kho; chủ shop cũng được.
                .requestMatchers(HttpMethod.POST, "/api/quan-tri/phieu-mua", "/api/quan-tri/phieu-kho")
                    .hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")
                .requestMatchers(HttpMethod.PATCH, "/api/quan-tri/phieu-mua/dong/*")
                    .hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")
                .requestMatchers(HttpMethod.POST, "/api/quan-tri/don-hang/*/xuat-kho", "/api/quan-tri/van-don/*/phan-cong")
                    .hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")
                .requestMatchers("/api/quan-tri/**").hasRole("SHOP_OWNER")
                .requestMatchers("/api/giao-hang/**").hasRole("DELIVERY_STAFF")
                .requestMatchers("/farm-owner/**").hasRole("FARM_OWNER")
                .requestMatchers("/field-staff/tien-do", "/field-staff/mua-vu", "/field-staff/nhat-ky", "/field-staff/tinh-trang",
                        "/field-staff/su-co", "/field-staff/de-xuat", "/field-staff/lo-thu-hoach").hasRole("FIELD_STAFF")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/shop-owner/**").hasRole("SHOP_OWNER")
                .requestMatchers("/staff/**").hasAnyRole("STAFF", "WAREHOUSE_STAFF")
                .requestMatchers("/field-staff/**").hasRole("DELIVERY_STAFF")
                .anyRequest().authenticated())
            .sessionManagement(session -> session.maximumSessions(-1).sessionRegistry(sessions))
            .formLogin(form -> form
                .loginPage("/dang-nhap")
                .successHandler((request, response, authentication) ->
                        response.sendRedirect(request.getContextPath() + home(authentication))))
            // Khách gõ thẳng URL cần đăng nhập: đưa về trang chủ, ở đó hộp thoại mời đăng nhập tự mở (shared/ui.js).
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, e) ->
                    response.sendRedirect(request.getContextPath() + "/?required")))
            .logout(logout -> logout.logoutUrl("/dang-xuat").logoutSuccessUrl("/dang-nhap?logout"));
        return http.build();
    }

    /** Trang đầu tiên sau khi đăng nhập, theo vai trò. */
    static String home(Authentication authentication) {
        var roles = authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        if (roles.contains("ROLE_ADMIN")) return "/admin/tai-khoan";
        if (roles.contains("ROLE_SHOP_OWNER")) return "/shop-owner/tong-quan";
        if (roles.contains("ROLE_STAFF") || roles.contains("ROLE_WAREHOUSE_STAFF")) return "/staff/tong-quan";
        if (roles.contains("ROLE_FARM_OWNER")) return "/farm-owner/tien-do";
        if (roles.contains("ROLE_FIELD_STAFF")) return "/field-staff/tien-do";
        if (roles.contains("ROLE_DELIVERY_STAFF")) return "/field-staff/giao-hang";
        return "/";
    }

    /** Danh sách phiên đăng nhập đang mở, để Admin khóa tài khoản/đổi quyền là thu hồi ngay. */
    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12); // SEC-01
    }
}

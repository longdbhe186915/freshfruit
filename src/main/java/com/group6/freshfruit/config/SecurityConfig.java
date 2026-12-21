package com.group6.freshfruit.config;

import com.group6.freshfruit.service.cart.CartService;
import com.group6.freshfruit.service.cart.CartMerge;
import com.group6.freshfruit.util.GuestCartCookie;
import java.net.URI;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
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
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;

/** Khách chỉ xem được trang chủ và sản phẩm, còn lại phải đăng nhập. Mỗi khu vực URL chỉ mở cho vai trò của actor đó.
 *
 * LƯU Ý KHI SỬA:
 * - Thứ tự requestMatchers quan trọng: Spring lấy luật khớp ĐẦU TIÊN. Luật cụ thể (vd POST /api/quan-tri/phieu-mua cho nhân viên kho) phải đứng trước luật chung /api/quan-tri/** chỉ cho chủ shop.
 * - Nhóm API quản trị TÀI KHOẢN (`/api/quan-tri/nguoi-dung/**`, `/api/quan-tri/tai-khoan-shop`, `/api/quan-tri/vai-tro`)
 *   chỉ dành cho ADMIN và PHẢI đứng trước `GET /api/quan-tri/**` (luật đó chỉ cho SHOP_OWNER/STAFF).
 * - Thêm API mới thì thêm test vào OrderApiPermissionTest. Không tắt CSRF.
 * - `maximumSessions(-1)` + bean `SessionRegistry` là điều kiện để Admin khóa tài khoản thu hồi được phiên đang mở.
 */
@Configuration
public class SecurityConfig {

    /** Khu vực API quản trị tài khoản, dùng chung cho matcher và test. */
    static final String[] ADMIN_ACCOUNT_APIS = {
            "/api/quan-tri/nguoi-dung", "/api/quan-tri/nguoi-dung/**",
            "/api/quan-tri/tai-khoan-shop", "/api/quan-tri/vai-tro"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessions,
                                           ObjectProvider<CartService> gioHang) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // PUBLIC ENDPOINT: đăng nhập, đăng ký, quên mật khẩu và tài nguyên tĩnh của các trang đó.
                .requestMatchers("/dang-nhap", "/dang-ky", "/quen-mat-khau", "/xac-nhan-otp", "/xac-nhan-otp/gui-lai",
                                 "/api/quen-mat-khau/**",
                                 "/css/**", "/js/**", "/images/**", "/uploads/**", "/error").permitAll()
                // PUBLIC ENDPOINT: khách chưa đăng nhập được xem trang chủ và sản phẩm.
                .requestMatchers(HttpMethod.GET, "/truy-xuat/*", "/api/truy-xuat/*", "/", "/san-pham", "/san-pham/*",
                                 "/api/trang-chu", "/api/san-pham", "/api/san-pham/*", "/api/san-pham/*/danh-gia",
                                 "/api/voucher/cong-khai", "/api/combo/cong-khai", "/combo/*", "/api/combo/*").permitAll()
                // PUBLIC ENDPOINT: giỏ tạm của khách chưa đăng nhập (cookie ff_guest, SPEC feat-dat-hang 2.2).
                // /api/gio-hang/gop KHÔNG nằm ở đây: chỉ khách đã đăng nhập trả lời câu hỏi gộp.
                .requestMatchers(HttpMethod.GET, "/gio-hang", "/api/gio-hang").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/gio-hang/dong", "/api/gio-hang/dong/combo", "/api/gio-hang/chap-nhan-gia-moi").permitAll()
                .requestMatchers(HttpMethod.PATCH, "/api/gio-hang/dong/*").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/api/gio-hang", "/api/gio-hang/dong/*").permitAll()
                // PUBLIC ENDPOINT: VNPay gọi IPN từ máy chủ của họ và đưa khách về trang trả về; chỉ tin chữ ký (PaymentService).
                .requestMatchers(HttpMethod.GET, "/api/thanh-toan/vnpay-ipn", "/thanh-toan/vnpay-tra-ve").permitAll()
                // Đặt đơn, đơn của tôi, thanh toán: chỉ khách. Đứng SAU luật VNPay công khai ở trên.
                .requestMatchers("/api/dat-hang/**", "/api/don-hang/**", "/api/thanh-toan/**").hasRole("CUSTOMER")
                // Quản trị tài khoản: chỉ Admin. Đứng trước luật GET /api/quan-tri/** bên dưới.
                .requestMatchers(ADMIN_ACCOUNT_APIS).hasRole("ADMIN")
                .requestMatchers("/khieu-nai", "/api/khieu-nai", "/api/khieu-nai/**").hasRole("CUSTOMER")
                .requestMatchers("/api/danh-gia", "/api/danh-gia/**").hasRole("CUSTOMER")
                .requestMatchers("/api/quan-tri/danh-gia", "/api/quan-tri/danh-gia/**").hasRole("SHOP_OWNER")
                .requestMatchers("/api/quan-tri/khuyen-mai", "/api/quan-tri/khuyen-mai/**").hasRole("SHOP_OWNER")
                .requestMatchers("/api/quan-tri/khieu-nai", "/api/quan-tri/khieu-nai/**").hasRole("SHOP_OWNER")
                // Số dư thành viên chỉ Shop Owner; không để Staff đọc qua luật GET quản trị chung.
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/diem/**").hasRole("SHOP_OWNER")
                // Cấu hình cửa hàng chỉ Shop Owner, kể cả đọc; đứng trước luật GET quản trị chung.
                .requestMatchers("/api/quan-tri/cau-hinh/**").hasRole("SHOP_OWNER")
                // API quản lý danh mục: Staff chỉ đọc, ghi là việc của Shop Owner.
                // Canh tác (module Farm Owner / Field Staff). Đứng trước các luật chung /api/quan-tri/**.
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/loai-cay").hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF", "FARM_OWNER")
                .requestMatchers(HttpMethod.PATCH, "/api/quan-tri/lo/*").hasRole("FARM_OWNER")
                .requestMatchers("/api/quan-tri/excel-canh-tac/**", "/api/quan-tri/nha-kinh/**", "/api/quan-tri/giong-cay/**", "/api/quan-tri/quy-trinh-canh-tac/**", "/api/quan-tri/lo/*/qr").hasRole("FARM_OWNER")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/mua-vu/**", "/api/quan-tri/su-co/**", "/api/quan-tri/de-xuat-thu-hoach/**").hasAnyRole("FARM_OWNER", "FIELD_STAFF")
                .requestMatchers(HttpMethod.POST, "/api/quan-tri/mua-vu/*/giai-doan/*", "/api/quan-tri/mua-vu/nhat-ky-nhieu", "/api/quan-tri/mua-vu/*/nhat-ky", "/api/quan-tri/mua-vu/*/tinh-trang", "/api/quan-tri/mua-vu/*/su-co", "/api/quan-tri/mua-vu/*/de-xuat-thu-hoach", "/api/quan-tri/mua-vu/*/thu-hoach", "/api/quan-tri/lo/*/ban-giao",
                        "/api/quan-tri/ban-giao/*/nhan-kho")
                    .hasRole("FIELD_STAFF")
                .requestMatchers(HttpMethod.PATCH, "/api/quan-tri/su-co/*/xu-ly").hasRole("FIELD_STAFF")
                .requestMatchers("/api/quan-tri/mua-vu/**", "/api/quan-tri/su-co/**", "/api/quan-tri/de-xuat-thu-hoach/**").hasRole("FARM_OWNER")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/lo-thu-hoach/**").hasAnyRole("FARM_OWNER", "FIELD_STAFF")
                .requestMatchers("/api/tep").hasAnyRole("FARM_OWNER", "FIELD_STAFF")
                .requestMatchers("/api/quan-tri/hoan-tien", "/api/quan-tri/hoan-tien/**").hasRole("SHOP_OWNER")
                .requestMatchers("/api/quan-tri/doanh-thu", "/api/quan-tri/doanh-thu/**").hasRole("SHOP_OWNER")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/don-hang/*/canh-bao-gia-von").hasRole("SHOP_OWNER")
                .requestMatchers(HttpMethod.GET, "/api/quan-tri/**").hasAnyRole("SHOP_OWNER", "STAFF", "WAREHOUSE_STAFF")
                // Nhập hàng: chủ shop quyết định (POST phiếu mua, PUT link hợp đồng rơi xuống luật chủ shop cuối danh sách);
                // nhân viên kho chỉ thực hiện: kiểm chất lượng từng dòng. Phiếu kho (hao hụt, hủy, điều chỉnh) chỉ nhân viên lập; chủ shop chỉ xem.
                .requestMatchers(HttpMethod.POST, "/api/quan-tri/phieu-kho")
                    .hasAnyRole("STAFF", "WAREHOUSE_STAFF")
                .requestMatchers(HttpMethod.PATCH, "/api/quan-tri/phieu-mua/dong/*")
                    .hasAnyRole("STAFF", "WAREHOUSE_STAFF")
                .requestMatchers(HttpMethod.POST, "/api/quan-tri/don-hang/*/xuat-kho", "/api/quan-tri/van-don/*/phan-cong",
                                "/api/quan-tri/van-don/*/ban-giao", "/api/quan-tri/van-don/*/giao-lai",
                                "/api/quan-tri/van-don/*/hoan-kho", "/api/quan-tri/van-don/*/nhan-hoan")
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
                .successHandler(dangNhapThanhCong(gioHang)))
            // Khách gõ thẳng URL cần đăng nhập: đưa về trang chủ, ở đó hộp thoại mời đăng nhập tự mở (shared/ui.js).
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, e) ->
                    response.sendRedirect(request.getContextPath() + "/?required")))
            .logout(logout -> logout.logoutUrl("/dang-xuat").logoutSuccessUrl("/dang-nhap?logout"));
        return http.build();
    }

    /**
     * Vai trò khác khách: về trang theo vai trò như cũ. Khách (home = "/"): gộp giỏ tạm (SPEC feat-dat-hang 2.2) rồi về
     * trang đã định vào trước khi bị đòi đăng nhập (yêu cầu ExceptionTranslationFilter lưu trong HttpSessionRequestCache),
     * không có thì về "/". Đi từ /thanh-toan thì hai giỏ có hàng được gộp luôn thay vì hỏi; có gộp (hay chuyển giỏ tạm)
     * thì mở /gio-hang thay vì /thanh-toan, để khách xem lại giỏ sau khi gộp rồi mới bấm thanh toán.
     * CartService lấy qua ObjectProvider: test lát cắt (@WebMvcTest) không có bean này thì bỏ qua bước gộp.
     */
    static AuthenticationSuccessHandler dangNhapThanhCong(ObjectProvider<CartService> gioHang) {
        var cache = new HttpSessionRequestCache();
        return (request, response, authentication) -> {
            String home = home(authentication);
            if (!"/".equals(home)) {
                response.sendRedirect(request.getContextPath() + home);
                return;
            }
            var saved = cache.getRequest(request, response);
            cache.removeRequest(request, response);
            String dich = saved == null ? request.getContextPath() + "/" : duongDan(saved.getRedirectUrl());
            // Yêu cầu nền của JS (fetch /api/...) không phải trang để mở lại.
            if (dich.startsWith(request.getContextPath() + "/api/")) dich = request.getContextPath() + "/";
            boolean tuThanhToan = dich.equals(request.getContextPath() + "/thanh-toan");
            var service = gioHang.getIfAvailable();
            var token = GuestCartCookie.doc(request);
            if (service != null && token.isPresent()) {
                var quyetDinh = service.sauDangNhap(token.get(), authentication.getName(), tuThanhToan);
                if (quyetDinh == CartMerge.QuyetDinh.CHUYEN_HET || quyetDinh == CartMerge.QuyetDinh.GOP_LUON) {
                    GuestCartCookie.xoa(response);
                    if (tuThanhToan) dich = request.getContextPath() + "/gio-hang";
                }
            }
            response.sendRedirect(dich);
        };
    }

    /** Chỉ lấy đường dẫn + query của URL đã lưu (không chuyển sang host khác), bỏ cờ `continue` Spring tự thêm. */
    static String duongDan(String url) {
        var uri = URI.create(url);
        String query = uri.getRawQuery() == null ? "" : Arrays.stream(uri.getRawQuery().split("&"))
                .filter(p -> !p.equals("continue") && !p.startsWith("continue="))
                .collect(Collectors.joining("&"));
        return uri.getRawPath() + (query.isEmpty() ? "" : "?" + query);
    }

    /** Trang đầu tiên sau khi đăng nhập, theo vai trò. */
    static String home(Authentication authentication) {
        var roles = authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        if (roles.contains("ROLE_ADMIN")) return "/admin/tai-khoan";
        if (roles.contains("ROLE_SHOP_OWNER")) return "/shop-owner/tong-quan";
        if (roles.contains("ROLE_STAFF") || roles.contains("ROLE_WAREHOUSE_STAFF")) return "/staff/tong-quan";
        if (roles.contains("ROLE_FARM_OWNER")) return "/farm-owner/mua-vu";
        if (roles.contains("ROLE_FIELD_STAFF")) return "/field-staff/mua-vu";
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

package com.group6.freshfruit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/** Khách chỉ xem được trang chủ và sản phẩm, còn lại phải đăng nhập. Mỗi khu vực URL chỉ mở cho vai trò của actor đó. */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // PUBLIC ENDPOINT: đăng nhập, đăng ký, quên mật khẩu và tài nguyên tĩnh của các trang đó.
                .requestMatchers("/dang-nhap", "/dang-ky", "/quen-mat-khau", "/xac-nhan-otp", "/xac-nhan-otp/gui-lai",
                                 "/css/**", "/js/**", "/images/**", "/error").permitAll()
                // PUBLIC ENDPOINT: khách chưa đăng nhập được xem trang chủ và sản phẩm.
                .requestMatchers(HttpMethod.GET, "/", "/san-pham", "/san-pham/*").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/shop-owner/**").hasRole("SHOP_OWNER")
                .requestMatchers("/staff/**").hasAnyRole("STAFF", "WAREHOUSE_STAFF")
                .requestMatchers("/field-staff/**").hasAnyRole("DELIVERY_STAFF", "FIELD_STAFF")
                .anyRequest().authenticated())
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
        if (roles.contains("ROLE_DELIVERY_STAFF") || roles.contains("ROLE_FIELD_STAFF")) return "/field-staff/giao-hang";
        return "/";
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12); // SEC-01
    }
}

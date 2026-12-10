package com.group6.freshfruit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // PUBLIC ENDPOINT: trang chủ và tài nguyên tĩnh cho guest xem.
                // Các trang giao diện demo (UI mock, không có dữ liệu thật) mở tạm để xem trước khi có đăng nhập.
                .requestMatchers("/", "/css/**", "/js/**", "/images/**", "/error").permitAll()
                .requestMatchers("/san-pham", "/san-pham/**", "/gio-hang", "/thanh-toan",
                                 "/don-hang-cua-toi", "/admin/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/dang-nhap", "/dang-ky", "/quen-mat-khau",
                                 "/tai-khoan/ho-so",
                                 "/thong-bao", "/thong-bao/**").permitAll()
                // UI mock phần đặt hàng, thanh toán (Long). Đóng lại khi có đăng nhập thật.
                .requestMatchers("/dat-hang/**", "/thanh-toan/**", "/don-hang-cua-toi/**").permitAll()
                // PUBLIC ENDPOINT: giao diện mô phỏng cục bộ, không có API dữ liệu thật.
                .requestMatchers("/giao-hang", "/khieu-nai", "/danh-gia").permitAll()
                .anyRequest().authenticated())
            // shortcut: form đăng nhập mặc định, thay khi Hiếu làm trang đăng nhập.
            .formLogin(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12); // SEC-01
    }
}

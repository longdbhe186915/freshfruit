package com.group6.freshfruit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
                .requestMatchers("/", "/css/**", "/js/**", "/images/**", "/error").permitAll()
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

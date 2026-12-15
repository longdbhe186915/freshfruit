package com.group6.freshfruit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Phát sự kiện phiên cho `SessionRegistry` (bean này khai báo trong SecurityConfig).
 * Thiếu nó thì phiên đã hủy vẫn nằm trong registry, và Admin khóa tài khoản sẽ không thu hồi được phiên.
 */
@Component
class LoginSessionConfig {

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}

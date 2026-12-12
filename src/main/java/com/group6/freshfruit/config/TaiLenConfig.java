package com.group6.freshfruit.config;

import java.nio.file.Path;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Phát ảnh đã tải lên: GET /uploads/<tên file> đọc từ thư mục uploads/ cạnh ứng dụng. */
@Configuration
class TaiLenConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(Path.of("uploads").toAbsolutePath().toUri().toString() + "/");
    }
}

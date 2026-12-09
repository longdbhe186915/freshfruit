package com.group6.freshfruit.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Màn hình back-office vận hành kho (giao diện mock, chưa có controller và dữ liệu thật). */
@Configuration
public class BackOfficeViewConfig implements WebMvcConfigurer {

    private static final String[] PAGES = {
        "danh-muc",
        "san-pham",
        "san-pham-sua",
        "gia",
        "nha-cung-cap",
        "phieu-mua",
        "phieu-mua-lap",
        "phieu-mua-chi-tiet",
        "lo",
        "lo-chi-tiet",
        "tem",
        "dong-goi",
        "ton-kho",
        "xuat-kho",
        "xuat-kho-chi-tiet",
        "huy-hang",
        "dieu-chinh-ton",
        "hoan-ve",
        "phieu-kho",
        "bao-cao",
        "khoa-lo",
        "so-do"
    };

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String page : PAGES) {
            registry.addViewController("/admin/van-hanh/" + page).setViewName("admin/van-hanh/" + page);
        }
    }
}

package com.group6.freshfruit.controller.common;

import static java.util.Map.entry;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** Trang back-office của Shop Owner và Staff. Chỉ trả khung trang; dữ liệu do JS gọi /api/**. */
@Controller
public class ManagementPageController {

    static final Map<String, String> SHOP_OWNER = Map.ofEntries(
            entry("danh-muc", "shop-owner/catalog/danh-muc"),
            entry("san-pham", "shop-owner/catalog/san-pham"),
            entry("bien-the", "shop-owner/catalog/bien-the"),
            entry("nha-cung-cap", "shop-owner/catalog/nha-cung-cap"),
            entry("nhap-hang", "shop-owner/purchase/nhap-hang"),
            entry("lo", "shop-owner/inventory/lo"),
            entry("ton-kho", "shop-owner/inventory/ton-kho"),
            entry("chi-tiet-ton-kho", "shop-owner/inventory/chi-tiet-ton-kho"),
            entry("phieu-kho", "shop-owner/inventory/phieu-kho"),
            entry("combo", "shop-owner/catalog/combo"),
            entry("chien-dich", "shop-owner/catalog/chien-dich"),
            entry("cau-hinh-diem", "shop-owner/catalog/cau-hinh-diem"),
            entry("danh-gia", "shop-owner/review/danh-gia"),
            entry("bao-cao", "shop-owner/report/bao-cao"));

    static final Map<String, String> STAFF = Map.ofEntries(
            entry("tong-quan", "staff/inventory/tong-quan"),
            entry("nhap-hang", "staff/purchase/nhap-hang"),
            entry("lo", "staff/inventory/lo"),
            entry("ton-kho", "staff/inventory/ton-kho"),
            entry("chi-tiet-ton-kho", "staff/inventory/chi-tiet-ton-kho"),
            entry("phieu-kho", "staff/inventory/phieu-kho"),
            entry("hoan-hang", "staff/inventory/hoan-hang"));

    @GetMapping("/shop-owner/{page}")
    String shopOwner(@PathVariable String page) {
        return view(SHOP_OWNER, page);
    }

    @GetMapping("/staff/{page}")
    String staff(@PathVariable String page) {
        return view(STAFF, page);
    }

    private static String view(Map<String, String> pages, String page) {
        String view = pages.get(page);
        if (view == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return view;
    }
}

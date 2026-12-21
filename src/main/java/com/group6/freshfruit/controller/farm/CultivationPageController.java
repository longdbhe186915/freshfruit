package com.group6.freshfruit.controller.farm;

import static java.util.Map.entry;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** Trang canh tác của Farm Owner và Field Staff. Chỉ trả khung trang; dữ liệu do JS gọi /api/quan-tri/**. */
@Controller
public class CultivationPageController {

    private static final Map<String, String> FARM_OWNER = Map.ofEntries(
            entry("tien-do", "redirect:/farm-owner/mua-vu"),
            entry("mua-vu", "farm-owner/season/mua-vu"),
            entry("nha-kinh", "farm-owner/catalog/nha-kinh"),
            entry("giong-cay", "farm-owner/catalog/giong-cay"),
            entry("quy-trinh", "farm-owner/catalog/quy-trinh"),
            entry("su-co", "farm-owner/incident/su-co"),
            entry("de-xuat", "farm-owner/harvest/de-xuat"),
            entry("lo-thu-hoach", "farm-owner/harvest/lo-thu-hoach"));

    private static final Map<String, String> FIELD_STAFF = Map.ofEntries(
            entry("tien-do", "redirect:/field-staff/mua-vu"),
            entry("mua-vu", "field-staff/season/mua-vu"),
            entry("nhat-ky", "field-staff/diary/nhat-ky"),
            entry("tinh-trang", "redirect:/field-staff/mua-vu"),
            entry("su-co", "field-staff/incident/su-co"),
            entry("de-xuat", "field-staff/harvest/de-xuat"),
            entry("lo-thu-hoach", "field-staff/harvest/lo-thu-hoach"));

    @GetMapping("/farm-owner/{page}")
    String farmOwner(@PathVariable String page) {
        return view(FARM_OWNER, page);
    }

    @GetMapping("/field-staff/{page:tien-do|mua-vu|su-co|de-xuat|lo-thu-hoach|nhat-ky|tinh-trang}")
    String fieldStaff(@PathVariable String page) {
        return view(FIELD_STAFF, page);
    }

    private static String view(Map<String, String> pages, String page) {
        String view = pages.get(page);
        if (view == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return view;
    }
}

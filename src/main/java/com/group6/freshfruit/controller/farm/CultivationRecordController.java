package com.group6.freshfruit.controller.farm;

import com.group6.freshfruit.service.farm.CropSeasonService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Bản in hồ sơ canh tác; người dùng in ra PDF bằng trình duyệt (chưa thêm thư viện PDF). */
@Controller
class CultivationRecordController {

    private final CropSeasonService seasons;

    CultivationRecordController(CropSeasonService seasons) {
        this.seasons = seasons;
    }

    @GetMapping("/api/quan-tri/mua-vu/{id}/ho-so-canh-tac/xuat-pdf")
    String print(@PathVariable long id, Model model) {
        model.addAttribute("season", seasons.detail(id));
        return "farm-owner/season/ho-so";
    }
}

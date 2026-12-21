package com.group6.freshfruit.controller.report;

import com.group6.freshfruit.dto.report.RevenueReportDto;
import com.group6.freshfruit.service.report.RevenueReportService;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API báo cáo doanh thu và lãi/lỗ gộp cho Chủ shop (`/shop-owner/doanh-thu`). Quyền kiểm ở `SecurityConfig`. */
@RestController
@RequestMapping("/api/quan-tri/doanh-thu")
class RevenueReportController {

    private final RevenueReportService service;

    RevenueReportController(RevenueReportService service) {
        this.service = service;
    }

    @GetMapping
    RevenueReportDto report(
            @RequestParam(value = "tu", required = false) String tu,
            @RequestParam(value = "den", required = false) String den,
            Principal user) {
        return service.report(tu, den, user.getName());
    }
}

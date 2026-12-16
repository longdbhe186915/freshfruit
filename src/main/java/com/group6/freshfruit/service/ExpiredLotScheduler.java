package com.group6.freshfruit.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Mỗi ngày tự khóa các lô đã quá hạn dùng, giống nút "Khóa lô hết hạn ngay" của chủ shop (cùng BatchService.lockExpired).
 * shortcut: chạy trong tiến trình ứng dụng lúc 00:05 giờ Việt Nam; ứng dụng tắt đúng giờ đó thì bỏ lượt và lô được khóa lượt sau hoặc khi bấm nút, nâng cấp khi chạy nhiều bản ứng dụng cùng lúc.
 */
@Component
@EnableScheduling
class ExpiredLotScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpiredLotScheduler.class);

    private final BatchService batches;

    ExpiredLotScheduler(BatchService batches) {
        this.batches = batches;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    void lockExpiredLots() {
        Object locked = batches.lockExpired().get("so_lo_khoa");
        log.info("Đã tự khóa {} lô hết hạn.", locked);
    }
}

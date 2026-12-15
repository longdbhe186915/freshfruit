package com.group6.freshfruit.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Bật @Scheduled (OverdueOrderCancelJob). Tắt bằng `freshfruit.lich-chay: false`;
 * test đặt giá trị này trong src/test/resources/config/application.yml để job không gọi DB khi chạy mvn verify.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "freshfruit.lich-chay", havingValue = "true", matchIfMissing = true)
class SchedulingConfig {
}

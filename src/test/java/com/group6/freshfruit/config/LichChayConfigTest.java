package com.group6.freshfruit.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Job theo lịch bật khi chạy app, tắt khi chạy test (nhờ src/test/resources/config/application.yml). */
class LichChayConfigTest {

    @Test
    void tatKhiChayTest() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(LichChayConfig.class)
                .run(ctx -> assertThat(ctx).doesNotHaveBean(LichChayConfig.class));
    }

    @Test
    void batMacDinhKhiChayApp() {
        new ApplicationContextRunner()
                .withUserConfiguration(LichChayConfig.class)
                .run(ctx -> assertThat(ctx).hasSingleBean(LichChayConfig.class));
    }
}

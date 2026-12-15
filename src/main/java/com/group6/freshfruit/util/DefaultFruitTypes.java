package com.group6.freshfruit.util;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** DB mới chưa có loại cây nào và chưa có màn tạo, thiếu nó thì không thêm được sản phẩm. */
@Component
class DefaultFruitTypes implements ApplicationRunner {

    private final JdbcClient jdbc;

    DefaultFruitTypes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("INSERT IGNORE INTO plant_types (name, shelf_life_days) VALUES ('Trái cây tươi', 7)").update();
    }
}

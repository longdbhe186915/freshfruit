package com.group6.freshfruit.util;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** DB mới chưa có loại cây nào và chưa có màn tạo, thiếu nó thì không thêm được sản phẩm. */
@Component
public class DefaultFruitTypes implements ApplicationRunner {

    private final JdbcClient jdbc;

    DefaultFruitTypes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public static final String GARDEN = "Nhà vườn";

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("INSERT IGNORE INTO plant_types (name, shelf_life_days) VALUES ('Trái cây tươi', 7)").update();
        if (jdbc.sql("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='plant_varieties' AND column_name='harvest_type'").query(Integer.class).single()==0) return;
        jdbc.sql("INSERT INTO categories(shop_id,name,is_visible) SELECT id,?,1 FROM shops sh "
                + "WHERE NOT EXISTS (SELECT 1 FROM categories c WHERE c.shop_id=sh.id AND c.name=?) "
                + "ON DUPLICATE KEY UPDATE is_visible=1").params(GARDEN,GARDEN).update();
        jdbc.sql("""
                INSERT INTO plant_varieties(plant_type_id,product_id,name,traits,suitable_conditions,is_active)
                SELECT p.plant_type_id,p.id,p.name,LEFT(COALESCE(p.description,''),1000),'',0
                FROM products p JOIN categories c ON c.id=p.category_id AND p.shop_id=c.shop_id
                WHERE c.name=? AND NOT EXISTS(SELECT 1 FROM plant_varieties v WHERE v.product_id=p.id)
                """).param(GARDEN).update();
    }
}

package com.group6.freshfruit.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.group6.freshfruit.FreshFruitApplication;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@Tag("db")
@SpringBootTest(classes = PromotionScopeDbTest.Config.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.sql.init.mode=never", "spring.jpa.hibernate.ddl-auto=none"})
@Transactional
class PromotionScopeDbTest {
    // Chỉ nạp repository. SELECT FOR UPDATE cần transaction thường, test không ghi dữ liệu.
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @AutoConfigurationPackage(basePackageClasses = FreshFruitApplication.class)
    static class Config {}

    @Test
    void onlyTheOwningShopCanLockTheListedVariant(@Autowired JdbcClient jdbc,
            @Autowired ProductVariantRepository variants, @Autowired VariantPriceRepository prices) {
        long shop = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        var rows = variants.forShop(shop, null);
        assumeFalse(rows.isEmpty(), "Cần ít nhất một quy cách trong shop.");
        assertTrue(rows.stream().allMatch(v -> v.getProduct().getShopId() == shop));
        var id = rows.getFirst().getId();
        assertTrue(prices.lockPromotion(shop + 1, id).isEmpty());
        assertEquals(id, prices.lockPromotion(shop, id).orElseThrow().getVariantId());
    }
}

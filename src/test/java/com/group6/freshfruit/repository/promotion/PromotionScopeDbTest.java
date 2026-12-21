package com.group6.freshfruit.repository.promotion;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.group6.freshfruit.FreshFruitApplication;
import com.group6.freshfruit.dto.promotion.Promotion;
import com.group6.freshfruit.util.PromotionPricing;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.repository.catalog.ProductVariantRepository;
import com.group6.freshfruit.repository.catalog.VariantPriceRepository;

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
    void mysqlGroupsSchedulesByShopAndVariantWithoutDuplicatingCartRows(@Autowired JdbcClient jdbc) {
        var pricing = new PromotionPricing(new JsonMapper(), Clock.systemUTC());
        var start = LocalDateTime.of(2026, 12, 18, 9, 0);
        var first = new Promotion(BigDecimal.TEN, start, start.plusHours(1));
        var second = new Promotion(BigDecimal.ONE, start.plusHours(1), start.plusHours(2));
        String sql = """
                WITH app_settings AS (
                    SELECT 1 shop_id, 'promotion_variant_7' setting_key, ? value_text
                    UNION ALL SELECT 1, 'promotion_event_test_7', ?
                    UNION ALL SELECT 2, 'promotion_event_other_7', ?
                    UNION ALL SELECT 1, 'promotion_event_test_8', ?
                )
                SELECT promo.value_text FROM (SELECT 1 shop_id) p CROSS JOIN (SELECT 7 id) v
                """ + VariantPriceRepository.PROMOTION_JOIN;
        var raw = jdbc.sql(sql).params(pricing.encode(first), pricing.encode(second),
                pricing.encode(first), pricing.encode(second)).query(String.class).single();
        assertEquals(2, new JsonMapper().readValue(raw, Promotion[].class).length);
        assertEquals(BigDecimal.ZERO, pricing.quote(BigDecimal.TEN, raw, first.start()).amount());
        assertEquals(BigDecimal.valueOf(9), pricing.quote(BigDecimal.TEN, raw, first.end()).amount());
    }

    @Test
    void onlyTheOwningShopCanLockTheListedVariant(@Autowired JdbcClient jdbc,
            @Autowired ProductVariantRepository variants, @Autowired VariantPriceRepository prices) {
        long shop = jdbc.sql("SELECT id FROM shops ORDER BY id LIMIT 1").query(Long.class).single();
        var rows = variants.forShop(shop, null);
        assumeFalse(rows.isEmpty(), "Cần ít nhất một quy cách trong shop.");
        assertTrue(rows.stream().allMatch(v -> v.getProduct().getShopId() == shop));
        var id = rows.getFirst().getId();
        prices.schedules(shop).forEach(line -> assertNotNull(line.getProductId()));
        prices.currentPrices(java.util.List.of(id)).forEach(row -> assertEquals(id, row.getVariantId()));
        assertTrue(prices.lockPromotion(shop + 1, id).isEmpty());
        assertEquals(id, prices.lockPromotion(shop, id).orElseThrow().getVariantId());
    }
}

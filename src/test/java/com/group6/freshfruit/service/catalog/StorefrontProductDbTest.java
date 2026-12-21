package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.group6.freshfruit.FreshFruitApplication;
import com.group6.freshfruit.repository.cart.CartRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@Tag("db")
@SpringBootTest(classes = StorefrontProductDbTest.CatalogConfig.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.datasource.hikari.read-only=true", "spring.sql.init.mode=never",
                "spring.jpa.hibernate.ddl-auto=none"})
@Transactional(readOnly = true)
class StorefrontProductDbTest {
    // Chỉ nạp các repository và dịch vụ đọc catalog, không chạy tác vụ tạo dữ liệu mẫu.
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @AutoConfigurationPackage(basePackageClasses = FreshFruitApplication.class)
    @Import(ProductService.class)
    static class CatalogConfig {}

    @Autowired ProductService products;
    @Autowired JdbcClient jdbc;

    @Test
    void detailUsesCurrentPriceAndSellableLotsOfTheListedSku() {
        var catalog = products.storefront();
        assumeFalse(catalog.isEmpty(), "Cần có sản phẩm đang bán để đối chiếu.");
        var requestedId = Long.getLong("storefront.productId");
        var listed = requestedId == null
                ? catalog.stream().filter(p -> !p.het_hang()).findFirst().orElse(catalog.getFirst())
                : catalog.stream().filter(p -> p.id().equals(requestedId)).findFirst().orElseThrow();
        var detail = products.storefrontProduct(listed.id());
        assertEquals(listed.sku_id(), detail.sku_id());
        var sku = detail.bien_the().stream().filter(v -> v.sku_id().equals(detail.sku_id())).findFirst().orElseThrow();
        var price = jdbc.sql("SELECT price FROM v_current_prices WHERE variant_id = ?")
                .param(sku.sku_id()).query(BigDecimal.class).single();
        assertEquals(0, price.compareTo(detail.gia()));
        assertEquals(0, price.compareTo(sku.gia()));
        var available = jdbc.sql("SELECT " + CartRepository.CON_BAN.replace("CURDATE()", "?")
                        + " FROM product_variants v WHERE v.id = ?")
                .params(StorefrontStock.today(), sku.sku_id()).query(Long.class).single();
        assertEquals(available.longValue(), sku.so_luong_con_ban());
        assertEquals(available == 0, detail.het_hang());
        var expiry = jdbc.sql("""
                SELECT MIN(l.expires_on) FROM product_variants v
                JOIN weight_units u ON u.id = v.weight_unit_id
                JOIN lots l ON l.product_id = v.product_id
                LEFT JOIN v_stock_by_lot_variant s ON s.lot_id = l.id AND s.variant_id = v.id
                WHERE v.id = ? AND l.expires_on >= ? AND l.status_code = 'passed'
                  AND (s.available > 0 OR (l.unit_cost_per_kg IS NOT NULL
                       AND fn_lot_raw_kg(l.id) >= v.quantity * u.factor_to_kg))
                """).params(sku.sku_id(), StorefrontStock.today()).query(LocalDate.class).optional();
        assertEquals(expiry.orElse(null), sku.han_gan_nhat());
        if (requestedId != null) {
            System.out.printf("Catalog product %d: %s / %s, available=%d, expiry=%s%n",
                    detail.id(), price, detail.quy_cach(), available, sku.han_gan_nhat());
        }
    }
}

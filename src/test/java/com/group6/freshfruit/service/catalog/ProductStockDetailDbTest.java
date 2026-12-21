package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.config.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.inventory.InventoryService;

/** Chi tiết tồn kho một sản phẩm trên DB thật, chỉ đọc. */
@Tag("db")
@SpringBootTest
@Transactional
class ProductStockDetailDbTest {

    @Autowired InventoryService kho;

    long anyProduct() {
        return ((Number) kho.productStock().getFirst().get("product_id")).longValue();
    }

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> variants(Map<String, Object> detail) {
        return (List<Map<String, Object>>) detail.get("bien_the");
    }

    @Test
    void ownerSeesProfitEqualToRevenueMinusCost() {
        var detail = kho.productDetail(anyProduct(), true);
        assertNotNull(detail.get("san_pham"));
        assertNotNull(detail.get("lo"));
        assertNotNull(detail.get("lo_bien_the"));
        for (var v : variants(detail)) {
            var revenue = (BigDecimal) v.get("doanh_thu");
            var cost = (BigDecimal) v.get("gia_von");
            assertEquals(0, revenue.subtract(cost).compareTo((BigDecimal) v.get("lai")));
        }
    }

    @Test
    void staffNeverGetsMoneyFields() {
        for (var v : variants(kho.productDetail(anyProduct(), false))) {
            assertFalse(v.containsKey("doanh_thu") || v.containsKey("gia_von") || v.containsKey("gia_von_goi") || v.containsKey("lai"));
            assertTrue(v.containsKey("da_ban"));
        }
    }

    @Test
    void unknownProductIsNotFound() {
        assertThrows(ApiException.class, () -> kho.productDetail(-1L, true));
    }
}

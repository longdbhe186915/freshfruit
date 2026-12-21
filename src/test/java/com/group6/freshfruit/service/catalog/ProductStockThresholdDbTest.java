package com.group6.freshfruit.service.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.LowStockRequest;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.inventory.InventoryService;

/** Ngưỡng tồn thấp do chủ shop đặt tay cho từng sản phẩm, trên DB thật. Mỗi test tự hoàn tác. */
@Tag("db")
@SpringBootTest
@Transactional
class ProductStockThresholdDbTest {

    @Autowired InventoryService kho;

    Map<String, Object> row(long productId) {
        return kho.productStock().stream().filter(r -> ((Number) r.get("product_id")).longValue() == productId).findFirst().orElseThrow();
    }

    @Test
    void noThresholdMeansNoWarning() {
        var first = kho.productStock().getFirst();
        assertNull(first.get("nguong_kg"));
        assertEquals(0, ((Number) first.get("ton_thap")).intValue());
    }

    @Test
    void thresholdAtOrAboveTotalWarnsAndRemovingItClearsTheWarning() {
        long id = ((Number) kho.productStock().getFirst().get("product_id")).longValue();

        kho.setLowStock(id, new LowStockRequest(new BigDecimal("999999")));
        assertTrue(((Number) row(id).get("ton_thap")).intValue() == 1);
        assertEquals(0, new BigDecimal("999999").compareTo((BigDecimal) row(id).get("nguong_kg")));
        assertNotNull(kho.stock());
        assertNotNull(kho.overview().get("sku_ton_thap"));

        kho.setLowStock(id, new LowStockRequest(null));
        assertNull(row(id).get("nguong_kg"));
        assertEquals(0, ((Number) row(id).get("ton_thap")).intValue());
    }

    @Test
    void unknownProductIsRejected() {
        assertThrows(ApiException.class, () -> kho.setLowStock(-1, new LowStockRequest(BigDecimal.ONE)));
    }
}

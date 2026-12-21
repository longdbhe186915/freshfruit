package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.config.ApiException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DeliveryAddressCatalogTest {
    @Test
    void exposes34ProvincesAndOnlyWardsMatchingAnOpenZone() {
        assertEquals(34, DeliveryAddressCatalog.PROVINCES.size());
        List<Map<String, Object>> zones = List.of(Map.of("id", 10L, "ten", "Phường Ba Đình"));
        var supported = DeliveryAddressCatalog.deliverable(zones);
        assertEquals(1, supported.size());
        assertEquals(10L, DeliveryAddressCatalog.requireWard("1", supported.getFirst().code(), zones).zoneId());
        assertThrows(ApiException.class,
                () -> DeliveryAddressCatalog.requireWard("79", supported.getFirst().code(), zones));
        assertTrue(DeliveryAddressCatalog.deliverable(List.of()).isEmpty());
    }
}

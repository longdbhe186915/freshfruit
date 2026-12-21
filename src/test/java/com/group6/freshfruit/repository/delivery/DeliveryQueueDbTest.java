package com.group6.freshfruit.repository.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@Tag("db")
@SpringBootTest
@Transactional(readOnly = true)
class DeliveryQueueDbTest {
    @Autowired DeliveryRepository shipping;
    @Autowired JdbcClient jdbc;

    @Test
    void queueAndShipmentsFollowOrderCreationDescendingAndExposeRequiredFields() {
        var queue=shipping.exportQueue();
        var expected=jdbc.sql("SELECT id FROM orders WHERE status_code='confirmed' ORDER BY created_at DESC,id DESC")
                .query(Long.class).list();
        assertEquals(expected,queue.stream().map(r->((Number)r.get("don_id")).longValue()).toList());
        assertNewest(queue);
        for(var row:queue) {
            assertTrue(row.containsKey("nguoi_nhan") && row.containsKey("sdt") && row.containsKey("tong_tien"));
        }
        var shipments=shipping.shipments(null,null);
        assertNewest(shipments);
        for(var row:shipments) {
            assertTrue(row.containsKey("ngay_dat"));
        }
    }

    private static void assertNewest(List<Map<String,Object>> rows) {
        for(int i=1;i<rows.size();i++) {
            var previous=rows.get(i-1);
            var current=rows.get(i);
            Instant a=Instant.parse(previous.get("ngay_dat").toString());
            Instant b=Instant.parse(current.get("ngay_dat").toString());
            assertTrue(a.isAfter(b) || a.equals(b) && ((Number)previous.get("don_id")).longValue()
                    >=((Number)current.get("don_id")).longValue());
        }
    }
}

package com.group6.freshfruit.service.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.group6.freshfruit.dto.order.PlaceOrderRequest;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

class OrderPlaceIsolationTest {

    // Mất annotation thì race lượt voucher/tồn kho/điểm quay lại mà các test DB khác vẫn xanh (chúng chạy trong giao dịch của test).
    @Test
    void placeChayOMucReadCommitted() throws Exception {
        Transactional tx = OrderService.class.getMethod("place", PlaceOrderRequest.class, String.class)
                .getAnnotation(Transactional.class);
        assertNotNull(tx, "OrderService.place phải có @Transactional riêng");
        assertEquals(Isolation.READ_COMMITTED, tx.isolation());
    }
}

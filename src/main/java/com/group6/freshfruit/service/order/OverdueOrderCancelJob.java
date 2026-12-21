package com.group6.freshfruit.service.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Mỗi phút hủy đơn online quá `payment_due_at` vẫn `pending_payment` (SPEC feat-dat-hang 2.6).
 * LUỒNG: @Scheduled -> OrderService.donQuaHan() -> OrderService.huyQuaHan(id) từng đơn.
 * LƯU Ý KHI SỬA:
 * - Mỗi đơn một transaction (gọi qua proxy của OrderService): một đơn lỗi không làm hoàn tác các đơn khác.
 * - Chạy nhiều instance cùng lúc vẫn an toàn: UPDATE có điều kiện chỉ để một bên hủy được, bên kia nhận 0 dòng.
 */
@Component
class OverdueOrderCancelJob {

    private static final Logger log = LoggerFactory.getLogger(OverdueOrderCancelJob.class);
    /** Mỗi lượt tối đa; còn thừa thì lượt sau (1 phút) làm tiếp. */
    static final int MOI_LUOT = 100;

    private final OrderService orders;

    OverdueOrderCancelJob(OrderService orders) {
        this.orders = orders;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    void chay() {
        for (long id : orders.donQuaHan(MOI_LUOT)) {
            try {
                orders.huyQuaHan(id);
            } catch (RuntimeException e) {
                log.warn("Không hủy được đơn quá hạn {}", id, e);
            }
        }
    }
}

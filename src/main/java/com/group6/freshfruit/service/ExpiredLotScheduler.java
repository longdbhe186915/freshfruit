package com.group6.freshfruit.service;

import com.group6.freshfruit.repository.InventoryRepository;
import com.group6.freshfruit.repository.PurchaseReceiptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Mỗi ngày tự khóa các lô đã quá hạn dùng, giống nút "Khóa lô hết hạn ngay" của chủ shop (cùng BatchService.lockExpired),
 * rồi báo chủ shop gộp thành mỗi loại một thông báo: lô đã khóa, lô sắp hết hạn, tồn thấp, phiếu mua quá hạn giao.
 * Bật tắt bằng SchedulingConfig (`freshfruit.lich-chay`).
 * shortcut: chạy trong tiến trình ứng dụng lúc 00:05 giờ Việt Nam; ứng dụng tắt đúng giờ đó thì bỏ lượt và lô được khóa lượt sau hoặc khi bấm nút, nâng cấp khi chạy nhiều bản ứng dụng cùng lúc (khi đó mỗi bản sẽ gửi trùng thông báo).
 */
@Component
class ExpiredLotScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpiredLotScheduler.class);

    private final BatchService batches;
    private final InventoryRepository inventory;
    private final PurchaseReceiptRepository receipts;
    private final NotificationService notifications;

    ExpiredLotScheduler(BatchService batches, InventoryRepository inventory, PurchaseReceiptRepository receipts,
            NotificationService notifications) {
        this.batches = batches;
        this.inventory = inventory;
        this.receipts = receipts;
        this.notifications = notifications;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    void lockExpiredLots() {
        long locked = ((Number) batches.lockExpired().get("so_lo_khoa")).longValue();
        log.info("Đã tự khóa {} lô hết hạn.", locked);
        alertOwner(locked);
    }

    /** Chỉ gửi loại nào có việc cần xử lý; mỗi loại một thông báo cho mỗi chủ shop. */
    void alertOwner(long locked) {
        var stock = inventory.overview();
        long expiring = ((Number) stock.get("lo_sap_het_han")).longValue();
        long low = ((Number) stock.get("sku_ton_thap")).longValue();
        long overdue = receipts.overdueDeliveries();
        if (locked > 0) {
            send("stock_alert", "Đã khóa " + locked + " lô hết hạn", "Hệ thống vừa khóa " + locked + " lô quá hạn sử dụng. Hãy xem mục Lô hàng để hủy hàng còn tồn.");
        }
        if (expiring > 0) {
            send("stock_alert", expiring + " lô sắp hết hạn", "Có " + expiring + " lô sắp đến hạn sử dụng. Hãy ưu tiên bán hoặc xử lý.");
        }
        if (low > 0) {
            send("stock_alert", low + " sản phẩm tồn thấp", "Có " + low + " sản phẩm có tổng kho bằng hoặc dưới ngưỡng bạn đã đặt. Hãy xem mục Tồn kho.");
        }
        if (overdue > 0) {
            send("system", overdue + " phiếu mua quá hạn giao", "Có " + overdue + " phiếu mua đã quá Hạn giao hàng mà nhà cung cấp chưa giao đủ.");
        }
    }

    private void send(String type, String title, String body) {
        notifications.guiChoVaiTro("shop_owner", type, title, body, null);
    }
}

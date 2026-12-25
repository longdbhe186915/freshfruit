package com.group6.freshfruit.service.inventory;

import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.inventory.PurchaseReceiptRepository;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.group6.freshfruit.service.notification.NotificationService;

/**
 * Mỗi ngày lúc 00:05: tự hủy hàng còn tồn của các lô đã quá hạn dùng (InventoryService.disposeExpired, ghi phiếu hủy và hao hụt do chủ shop đứng tên),
 * rồi khóa các lô đó (BatchService.lockExpired), rồi báo chủ shop gộp thành mỗi loại một thông báo: hàng đã hủy, lô đã khóa, lô sắp hết hạn, tồn thấp, phiếu mua quá hạn giao.
 * Bật tắt bằng SchedulingConfig (`freshfruit.lich-chay`).
 * shortcut: chạy trong tiến trình ứng dụng lúc 00:05 giờ Việt Nam; ứng dụng tắt đúng giờ đó thì bỏ lượt và lô được hủy và khóa ở lượt sau, nâng cấp khi chạy nhiều bản ứng dụng cùng lúc (khi đó mỗi bản sẽ gửi trùng thông báo).
 */
@Component
class ExpiredLotScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpiredLotScheduler.class);

    private final BatchService batches;
    private final InventoryService kho;
    private final InventoryRepository inventory;
    private final PurchaseReceiptRepository receipts;
    private final NotificationService notifications;

    ExpiredLotScheduler(BatchService batches, InventoryService kho, InventoryRepository inventory, PurchaseReceiptRepository receipts,
            NotificationService notifications) {
        this.batches = batches;
        this.kho = kho;
        this.inventory = inventory;
        this.receipts = receipts;
        this.notifications = notifications;
    }

    /** Tự chạy 00:05 giờ Việt Nam: hủy hàng quá hạn, khóa lô, rồi báo chủ shop. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    void lockExpiredLots() {
        // Hủy trước khi khóa; hủy lỗi thì vẫn khóa lô để hàng quá hạn không bán được, lượt sau sẽ hủy tiếp.
        Map<String, Object> disposed = Map.of("so_lo", 0, "so_phieu", 0, "lo_thieu_gia", 0);
        try {
            disposed = kho.disposeExpired();
        } catch (RuntimeException e) {
            log.error("Không tự hủy được hàng quá hạn.", e);
        }
        long locked = ((Number) batches.lockExpired().get("so_lo_khoa")).longValue();
        log.info("Đã tự hủy hàng của {} lô ({} phiếu), khóa {} lô hết hạn.", disposed.get("so_lo"), disposed.get("so_phieu"), locked);
        alertDisposed(disposed);
        alertOwner(locked);
    }

    /** Báo chủ shop hàng đã tự hủy, và lô quá hạn chưa có giá nhập nên phải xử lý tay. */
    void alertDisposed(Map<String, Object> disposed) {
        long lots = ((Number) disposed.get("so_lo")).longValue();
        long noCost = ((Number) disposed.get("lo_thieu_gia")).longValue();
        if (lots > 0) {
            send("stock_alert", "Đã tự hủy hàng của " + lots + " lô quá hạn", "Hệ thống đã lập " + disposed.get("so_phieu") + " phiếu hủy và hao hụt cho hàng quá hạn sử dụng. Xem mục Lịch sử tồn kho.");
        }
        if (noCost > 0) {
            send("stock_alert", noCost + " lô quá hạn chưa tự hủy được", "Có " + noCost + " lô quá hạn chưa có giá nhập nên không ghi được giá vốn. Hãy nhập giá nhập cho lô, hệ thống sẽ hủy ở lượt sau.");
        }
    }

    /** Chỉ gửi loại nào có việc cần xử lý; mỗi loại một thông báo cho mỗi chủ shop. */
    void alertOwner(long locked) {
        var stock = inventory.overview();
        long expiring = ((Number) stock.get("lo_sap_het_han")).longValue();
        long low = ((Number) stock.get("sku_ton_thap")).longValue();
        long overdue = receipts.overdueDeliveries();
        if (locked > 0) {
            send("stock_alert", "Đã khóa " + locked + " lô hết hạn", "Hệ thống vừa khóa " + locked + " lô quá hạn sử dụng, các lô này không còn bán được.");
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

    /** Gửi một thông báo cho mọi chủ shop. */
    private void send(String type, String title, String body) {
        notifications.guiChoVaiTro("shop_owner", type, title, body, null);
    }
}

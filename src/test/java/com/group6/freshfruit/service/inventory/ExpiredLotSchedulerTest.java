package com.group6.freshfruit.service.inventory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.inventory.PurchaseReceiptRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.group6.freshfruit.service.notification.NotificationService;

class ExpiredLotSchedulerTest {

    final InventoryRepository inventory = mock(InventoryRepository.class);
    final PurchaseReceiptRepository receipts = mock(PurchaseReceiptRepository.class);
    final NotificationService notifications = mock(NotificationService.class);
    final ExpiredLotScheduler scheduler = new ExpiredLotScheduler(mock(BatchService.class), mock(InventoryService.class), inventory, receipts, notifications);

    @Test
    void nothingToDoSendsNothing() {
        when(inventory.overview()).thenReturn(Map.of("sku_ton_thap", 0L, "lo_sap_het_han", 0L, "don_cho_xuat", 0L));
        when(receipts.overdueDeliveries()).thenReturn(0L);

        scheduler.alertOwner(0);

        verify(notifications, never()).guiChoVaiTro(anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void sendsOneNoticeForEachKindThatHasWork() {
        when(inventory.overview()).thenReturn(Map.of("sku_ton_thap", 3L, "lo_sap_het_han", 2L, "don_cho_xuat", 0L));
        when(receipts.overdueDeliveries()).thenReturn(1L);

        scheduler.alertOwner(4);

        verify(notifications).guiChoVaiTro(eq("shop_owner"), eq("stock_alert"), eq("Đã khóa 4 lô hết hạn"), anyString(), any());
        verify(notifications).guiChoVaiTro(eq("shop_owner"), eq("stock_alert"), eq("2 lô sắp hết hạn"), anyString(), any());
        verify(notifications).guiChoVaiTro(eq("shop_owner"), eq("stock_alert"), eq("3 sản phẩm tồn thấp"), anyString(), any());
        verify(notifications).guiChoVaiTro(eq("shop_owner"), eq("system"), eq("1 phiếu mua quá hạn giao"), anyString(), any());
    }
}

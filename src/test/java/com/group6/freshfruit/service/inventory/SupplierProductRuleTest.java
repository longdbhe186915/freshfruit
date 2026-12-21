package com.group6.freshfruit.service.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
import com.group6.freshfruit.dto.inventory.SupplierProductsRequest;
import com.group6.freshfruit.entity.inventory.Supplier;
import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import com.group6.freshfruit.repository.inventory.PurchaseReceiptRepository;
import com.group6.freshfruit.repository.inventory.SupplierProductRepository;
import com.group6.freshfruit.repository.inventory.SupplierRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.group6.freshfruit.dto.inventory.UpdateSupplierRequest;
import com.group6.freshfruit.service.notification.NotificationService;

/** Quy tắc gắn sản phẩm với nhà cung cấp và kiểm sản phẩm khi lập phiếu mua (không cần DB). */
class SupplierProductRuleTest {

    private SupplierRepository suppliers;
    private SupplierProductRepository links;
    private SupplierService service;
    private Supplier supplier;

    @BeforeEach
    void setUp() {
        suppliers = mock(SupplierRepository.class);
        links = mock(SupplierProductRepository.class);
        service = new SupplierService(suppliers, mock(ProductRepository.class), mock(PurchaseReceiptRepository.class), links);
        supplier = new Supplier();
        supplier.setActive(true);
        when(suppliers.findById(1L)).thenReturn(Optional.of(supplier));
    }

    @Test
    void addsProductAlsoOwnedByAnotherSupplier() {
        when(links.existing(any())).thenReturn(List.of(5L));
        when(links.productIdsOf(1L)).thenReturn(List.of());

        service.setProducts(1L, new SupplierProductsRequest(List.of(5L)));

        verify(links).add(1L, List.of(5L));
        verify(links, never()).remove(any(Long.class), any());
    }

    @Test
    void removesOnlyProductsLeftOutOfTheList() {
        when(links.existing(any())).thenReturn(List.of(6L));
        when(links.productIdsOf(1L)).thenReturn(List.of(5L, 6L));

        service.setProducts(1L, new SupplierProductsRequest(List.of(6L)));

        verify(links).remove(1L, List.of(5L));
        verify(links, never()).add(any(Long.class), any());
    }

    @Test
    void unchangedListWritesNothing() {
        when(links.existing(any())).thenReturn(List.of(5L));
        when(links.productIdsOf(1L)).thenReturn(List.of(5L));

        service.setProducts(1L, new SupplierProductsRequest(List.of(5L)));

        verify(links, never()).add(any(Long.class), any());
        verify(links, never()).remove(any(Long.class), any());
    }

    @Test
    void unknownProductIs404() {
        when(links.existing(any())).thenReturn(List.of());

        var e = assertThrows(ApiException.class, () -> service.setProducts(1L, new SupplierProductsRequest(List.of(99L))));

        assertEquals(404, e.status().value());
    }

    @Test
    void inactiveSupplierCannotGetNewProducts() {
        supplier.setActive(false);
        when(links.existing(any())).thenReturn(List.of(5L));
        when(links.productIdsOf(1L)).thenReturn(List.of());

        var e = assertThrows(ApiException.class, () -> service.setProducts(1L, new SupplierProductsRequest(List.of(5L))));

        assertEquals(409, e.status().value());
        verify(links, never()).add(any(Long.class), any());
    }

    @Test
    void inactiveSupplierCanStillDropProducts() {
        supplier.setActive(false);
        when(links.productIdsOf(1L)).thenReturn(List.of(5L));

        service.setProducts(1L, new SupplierProductsRequest(List.of()));

        verify(links).remove(1L, List.of(5L));
    }

    @Test
    void cannotResumeSupplierWithExpiredContract() {
        supplier.setActive(false);
        supplier.setContractValidTo(LocalDate.now().minusDays(1));

        var e = assertThrows(ApiException.class, () -> service.update(1L,
                new com.group6.freshfruit.dto.inventory.UpdateSupplierRequest(null, null, null, true, null, null, null)));

        assertEquals(409, e.status().value());
    }

    @Test
    void canResumeSupplierWhileContractStillValid() {
        supplier.setActive(false);
        supplier.setContractValidTo(LocalDate.now().plusDays(30));

        service.update(1L, new com.group6.freshfruit.dto.inventory.UpdateSupplierRequest(null, null, null, true, null, null, null));

        org.junit.jupiter.api.Assertions.assertTrue(supplier.isActive());
    }

    @Test
    void expiredContractBlocksNewReceipt() {
        var receipts = mock(PurchaseReceiptRepository.class);
        when(receipts.supplierActive(1L)).thenReturn(true);
        when(receipts.contractExpired(any(Long.class), any())).thenReturn(true);
        var receiptService = new PurchaseReceiptService(receipts, mock(InventoryRepository.class), mock(UserRepository.class),
                mock(NotificationService.class), links);
        var line = new PurchaseReceiptLineRequest(7L, BigDecimal.ONE, BigDecimal.TEN, null, LocalDate.now().plusDays(10));

        var e = assertThrows(ApiException.class, () -> receiptService.create(new PurchaseReceiptRequest(1L, List.of(line)), "a@b.c"));

        assertEquals(400, e.status().value());
        assertEquals("ncc_id", e.field());
        verify(receipts, never()).insertReceipt(any(Long.class), any(Long.class), any(), any(), any(Long.class), any(), any());
    }

    @Test
    void receiptLineMustUseProductOfChosenSupplier() {
        var receipts = mock(PurchaseReceiptRepository.class);
        when(receipts.supplierActive(1L)).thenReturn(true);
        when(receipts.productExists(7L)).thenReturn(true);
        when(links.belongs(7L, 1L)).thenReturn(false);
        var receiptService = new PurchaseReceiptService(receipts, mock(InventoryRepository.class), mock(UserRepository.class),
                mock(NotificationService.class), links);
        var line = new PurchaseReceiptLineRequest(7L, BigDecimal.ONE, BigDecimal.TEN, null, LocalDate.now().plusDays(10));

        var e = assertThrows(ApiException.class, () -> receiptService.create(new PurchaseReceiptRequest(1L, List.of(line)), "a@b.c"));

        assertEquals(400, e.status().value());
        assertEquals("dong[0].san_pham_id", e.field());
        verify(receipts, never()).insertReceipt(any(Long.class), any(Long.class), any(), any(), any(Long.class), any(), any());
    }
}

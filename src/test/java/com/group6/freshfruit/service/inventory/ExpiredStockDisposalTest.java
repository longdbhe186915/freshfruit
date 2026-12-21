package com.group6.freshfruit.service.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.inventory.InventoryRepository.BienTheKho;
import com.group6.freshfruit.repository.inventory.InventoryRepository.LoKho;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ExpiredStockDisposalTest {

    final InventoryRepository kho = mock(InventoryRepository.class);
    final UserRepository people = mock(UserRepository.class);
    final InventoryService service = new InventoryService(kho, people);

    ExpiredStockDisposalTest() {
        when(people.shopId()).thenReturn(1L);
        when(people.ownerId()).thenReturn(Optional.of(9L));
    }

    @Test
    void disposesFreePackedUnitsAndRawKgOfExpiredLot() {
        when(kho.expiredLotsWithStock()).thenReturn(List.of(5L));
        when(kho.lot(5L)).thenReturn(Optional.of(new LoKho(5L, 2L, "passed", new BigDecimal("20000"))));
        when(kho.packedVariants(5L)).thenReturn(List.of(7L));
        when(kho.variant(7L)).thenReturn(Optional.of(new BienTheKho(2L, new BigDecimal("0.5"))));
        when(kho.onHand(5L, 7L)).thenReturn(5L);
        when(kho.reserved(5L, 7L)).thenReturn(2L);
        when(kho.rawKg(5L)).thenReturn(new BigDecimal("4.500"));
        when(kho.insertDoc(anyLong(), anyString(), eq("disposal"), anyString(), eq(9L))).thenReturn(100L);
        when(kho.insertDoc(anyLong(), anyString(), eq("loss"), anyString(), eq(9L))).thenReturn(101L);

        var result = service.disposeExpired();

        // 5 gói tồn, 2 đang giữ cho đơn: chỉ hủy 3 gói, giá vốn gói 0,5 kg x 20.000 = 10.000.
        verify(kho).insertLine(100L, 5L, 7L, -3, BigDecimal.ZERO, new BigDecimal("10000.00"));
        verify(kho).insertLine(101L, 5L, null, 0, new BigDecimal("-4.500"), new BigDecimal("20000"));
        assertEquals(1, result.get("so_lo"));
        assertEquals(2, result.get("so_phieu"));
        assertEquals(0, result.get("lo_thieu_gia"));
    }

    @Test
    void skipsExpiredLotWithoutCostAndCountsIt() {
        when(kho.expiredLotsWithStock()).thenReturn(List.of(6L));
        when(kho.lot(6L)).thenReturn(Optional.of(new LoKho(6L, 2L, "passed", null)));

        var result = service.disposeExpired();

        verify(kho, never()).insertDoc(anyLong(), anyString(), anyString(), anyString(), anyLong());
        assertEquals(0, result.get("so_lo"));
        assertEquals(1, result.get("lo_thieu_gia"));
    }

    @Test
    void doesNothingWhenNoExpiredStock() {
        when(kho.expiredLotsWithStock()).thenReturn(List.of());

        var result = service.disposeExpired();

        verify(kho, never()).insertDoc(anyLong(), anyString(), anyString(), anyString(), anyLong());
        assertEquals(0, result.get("so_phieu"));
    }
}

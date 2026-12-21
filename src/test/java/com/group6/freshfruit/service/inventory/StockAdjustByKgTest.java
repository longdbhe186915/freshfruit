package com.group6.freshfruit.service.inventory;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.StockSlipRequest;
import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.inventory.InventoryRepository.BienTheKho;
import com.group6.freshfruit.repository.inventory.InventoryRepository.LoKho;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Lô 5: 8,5 kg thô + 3 gói 0,5 kg (2 gói đang giữ cho đơn) = 10 kg theo sổ. */
class StockAdjustByKgTest {

    static final BigDecimal COST = new BigDecimal("20000");
    final InventoryRepository kho = mock(InventoryRepository.class);
    final UserRepository people = mock(UserRepository.class);
    final InventoryService service = new InventoryService(kho, people);

    StockAdjustByKgTest() {
        when(people.userId("staff@test")).thenReturn(Optional.of(3L));
        when(people.shopId()).thenReturn(1L);
        when(kho.lot(5L)).thenReturn(Optional.of(new LoKho(5L, 2L, "passed", COST)));
        when(kho.rawKg(5L)).thenReturn(new BigDecimal("8.500"));
        when(kho.packedVariants(5L)).thenReturn(List.of(7L));
        when(kho.variant(7L)).thenReturn(Optional.of(new BienTheKho(2L, new BigDecimal("0.5"))));
        when(kho.onHand(5L, 7L)).thenReturn(3L);
        when(kho.reserved(5L, 7L)).thenReturn(2L);
        when(kho.insertDoc(anyLong(), anyString(), anyString(), anyString(), anyLong())).thenReturn(50L);
    }

    void count(String kg, String reason) {
        service.create(new StockSlipRequest("dieu_chinh", 5L, null, null, new BigDecimal(kg), null, reason), "staff@test");
    }

    @Test
    void countingMoreAddsRawKg() {
        count("11.250", "đếm lại");
        verify(kho).insertLine(50L, 5L, null, 0, new BigDecimal("1.250"), COST);
    }

    @Test
    void countingLessWithinRawKgWritesLoss() {
        count("9", "đếm lại");
        verify(kho).insertDoc(eq(1L), anyString(), eq("loss"), eq("đếm lại"), eq(3L));
        verify(kho).insertLine(50L, 5L, null, 0, new BigDecimal("-1.000"), COST);
        verify(kho, never()).insertLine(anyLong(), anyLong(), eq(7L), anyInt(), any(), any());
    }

    @Test
    void shortfallBeyondRawKgDisposesFreePacksAndReturnsOverage() {
        // 10 -> 1,2 kg: thiếu 8,8 = 8,5 kg thô + 0,3 kg; hủy 1 gói rảnh (0,5 kg), dư 0,2 kg cộng lại kg thô
        count("1.2", "đếm lại");
        verify(kho).insertLine(50L, 5L, null, 0, new BigDecimal("-8.500"), COST);
        verify(kho).insertLine(50L, 5L, 7L, -1, BigDecimal.ZERO, new BigDecimal("10000.00"));
        verify(kho).insertLine(50L, 5L, null, 0, new BigDecimal("0.200"), COST);
    }

    @Test
    void cannotCutIntoPacksHeldForOrders() {
        // sổ 10 kg, giữ cho đơn 1 kg, gói rảnh 0,5 kg: đếm 0,2 kg thiếu 9,8 kg, vượt phần trừ được
        assertThrows(ApiException.class, () -> count("0.2", "đếm lại"));
        verify(kho, never()).insertLine(anyLong(), anyLong(), any(), anyInt(), any(), any());
    }

    @Test
    void sameAsLedgerOrNoReasonIsRejected() {
        assertThrows(ApiException.class, () -> count("10", "đếm lại"));
        assertThrows(ApiException.class, () -> count("9", " "));
    }

}

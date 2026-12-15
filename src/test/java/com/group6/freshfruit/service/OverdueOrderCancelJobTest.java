package com.group6.freshfruit.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Job hủy từng đơn; một đơn lỗi không chặn các đơn sau. */
class HuyDonQuaHanJobTest {

    @Test
    void motDonLoiVanHuyCacDonConLai() {
        var orders = mock(DonHangService.class);
        when(orders.donQuaHan(HuyDonQuaHanJob.MOI_LUOT)).thenReturn(List.of(1L, 2L, 3L));
        when(orders.huyQuaHan(2L)).thenThrow(new IllegalStateException("DB lỗi"));

        new HuyDonQuaHanJob(orders).chay();

        verify(orders).huyQuaHan(1L);
        verify(orders).huyQuaHan(2L);
        verify(orders).huyQuaHan(3L);
    }
}

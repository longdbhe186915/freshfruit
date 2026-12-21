package com.group6.freshfruit.service.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.group6.freshfruit.service.delivery.ShippingFee.DongKg;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Phí ship lẻ/lô: tổng kg (g quy về kg, combo theo thành phần), phí cố định 15.000, phụ phí lô. */
class ShippingFeeTest {

    private static final BigDecimal KG = BigDecimal.ONE;
    private static final BigDecimal G = new BigDecimal("0.001");
    private static final BigDecimal NGUONG_LO = new BigDecimal("30");
    private static final BigDecimal PHU_PHI = new BigDecimal("20000");

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    @Test
    void tongKgQuyGVeKgVaTinhComboTheoThanhPhan() {
        var dong = List.of(
                new DongKg(3, 1, d("1"), KG),     // 3 gói 1 kg
                new DongKg(4, 1, d("500"), G),    // 4 gói 500 g = 2 kg
                // 2 combo, mỗi combo 2 gói 1 kg + 1 gói 500 g = 2,5 kg -> 5 kg
                new DongKg(2, 2, d("1"), KG),
                new DongKg(2, 1, d("500"), G));
        assertEquals(0, d("10").compareTo(ShippingFee.tongKg(dong)));
    }

    @Test
    void donLeChiTraPhiCoDinh() {
        var kq = ShippingFee.tinh(d("29.999"), NGUONG_LO, PHU_PHI);
        assertEquals(ShippingFee.LE, kq.loaiDon(), "dưới 30 kg vẫn là đơn lẻ");
        assertEquals(0, d("15000").compareTo(kq.tong()));
        assertEquals("Đơn lẻ: phí giao hàng 15.000 đ.", kq.giaiThich());
    }

    @Test
    void donLoCongPhuPhiLo() {
        var kq = ShippingFee.tinh(d("30"), NGUONG_LO, PHU_PHI);
        assertEquals(ShippingFee.LO, kq.loaiDon(), "đúng 30 kg là đơn lô");
        assertEquals(0, d("35000").compareTo(kq.tong()));
        assertEquals("Đơn từ 30 kg: phí giao hàng 15.000 đ + phụ phí hàng lô 20.000 đ.", kq.giaiThich());
    }
}

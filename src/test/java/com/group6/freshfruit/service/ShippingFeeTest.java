package com.group6.freshfruit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.group6.freshfruit.service.ShippingFee.DongKg;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Phí ship lẻ/lô: tổng kg (g quy về kg, combo theo thành phần), ngưỡng miễn phí, phí vùng, phụ phí lô. */
class ShippingFeeTest {

    private static final BigDecimal KG = BigDecimal.ONE;
    private static final BigDecimal G = new BigDecimal("0.001");
    private static final BigDecimal NGUONG_LO = new BigDecimal("10");
    private static final BigDecimal PHU_PHI = new BigDecimal("20000");
    private static final BigDecimal PHI_VUNG = new BigDecimal("20000");
    private static final BigDecimal MIEN_PHI = new BigDecimal("300000");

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
    void donLeChuaDuNguongTraPhiVungVaSoTienConThieu() {
        var kq = ShippingFee.tinh(d("255000"), d("3"), PHI_VUNG, MIEN_PHI, NGUONG_LO, PHU_PHI);
        assertEquals(ShippingFee.LE, kq.loaiDon());
        assertEquals(0, PHI_VUNG.compareTo(kq.tong()));
        assertEquals(0, d("45000").compareTo(kq.conThieuDeMienPhi()));
        assertEquals("Đơn lẻ: phí 20.000 đ, miễn phí từ 300.000 đ (còn thiếu 45.000 đ).", kq.giaiThich());
    }

    @Test
    void donLeDuNguongMienPhi() {
        var kq = ShippingFee.tinh(d("300000"), d("9.999"), PHI_VUNG, MIEN_PHI, NGUONG_LO, PHU_PHI);
        assertEquals(ShippingFee.LE, kq.loaiDon(), "dưới 10 kg vẫn là đơn lẻ");
        assertEquals(0, BigDecimal.ZERO.compareTo(kq.tong()));
        assertEquals(0, BigDecimal.ZERO.compareTo(kq.conThieuDeMienPhi()));
    }

    @Test
    void donLoCongPhuPhiVaPhuPhiKhongDuocMien() {
        var chuaDu = ShippingFee.tinh(d("100000"), d("10"), PHI_VUNG, MIEN_PHI, NGUONG_LO, PHU_PHI);
        assertEquals(ShippingFee.LO, chuaDu.loaiDon(), "đúng 10 kg là đơn lô");
        assertEquals(0, d("40000").compareTo(chuaDu.tong()));
        assertEquals("Đơn từ 10 kg: phí vùng 20.000 đ + phụ phí hàng lô 20.000 đ.", chuaDu.giaiThich());

        var duNguong = ShippingFee.tinh(d("500000"), d("12"), PHI_VUNG, MIEN_PHI, NGUONG_LO, PHU_PHI);
        assertEquals(0, BigDecimal.ZERO.compareTo(duNguong.phiCoBan()));
        assertEquals(0, PHU_PHI.compareTo(duNguong.tong()), "đủ ngưỡng chỉ miễn phí vùng, vẫn trả phụ phí lô");
    }

    @Test
    void khongCoNguongThiKhongBaoGioMienPhi() {
        var kq = ShippingFee.tinh(d("9000000"), d("1"), PHI_VUNG, null, NGUONG_LO, PHU_PHI);
        assertEquals(0, PHI_VUNG.compareTo(kq.tong()));
        assertEquals(0, BigDecimal.ZERO.compareTo(kq.conThieuDeMienPhi()));
        assertEquals("Đơn lẻ: phí 20.000 đ.", kq.giaiThich());
    }
}

package com.group6.freshfruit.service.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Chia giảm voucher + điểm xuống dòng đơn: tổng khớp, không dòng nào âm hay vượt thành tiền. */
class DiscountSplitTest {

    private static List<BigDecimal> bd(long... v) {
        return java.util.Arrays.stream(v).mapToObj(BigDecimal::valueOf).toList();
    }

    private static void assertHopLe(List<BigDecimal> thanhTien, BigDecimal tongGiam, List<BigDecimal> giam) {
        BigDecimal tong = BigDecimal.ZERO;
        for (int i = 0; i < giam.size(); i++) {
            assertTrue(giam.get(i).signum() >= 0, "giảm âm ở dòng " + i);
            assertTrue(giam.get(i).compareTo(thanhTien.get(i)) <= 0, "giảm vượt thành tiền ở dòng " + i);
            tong = tong.add(giam.get(i));
        }
        assertEquals(0, tong.compareTo(tongGiam), "tổng giảm các dòng phải bằng tổng giảm của đơn");
    }

    @Test
    void chiaTheoTyLeVaDonPhanLe() {
        var thanhTien = bd(90000, 120000);
        var giam = OrderService.chiaGiam(thanhTien, BigDecimal.valueOf(26000));
        assertHopLe(thanhTien, BigDecimal.valueOf(26000), giam);
        assertEquals(0, giam.get(0).compareTo(BigDecimal.valueOf(11143)));
        assertEquals(0, giam.get(1).compareTo(BigDecimal.valueOf(14857)));
    }

    @Test
    void phanLeKhongDonVaoDongCuoiKhiDongCuoiNho() {
        // Dòng cuối chỉ 1 đồng: phần lẻ phải rải sang dòng khác, không làm dòng cuối âm.
        var thanhTien = bd(99999, 1);
        var giam = OrderService.chiaGiam(thanhTien, BigDecimal.valueOf(100000));
        assertHopLe(thanhTien, BigDecimal.valueOf(100000), giam);
    }

    @Test
    void khongGiamThiMoiDongBangKhong() {
        var thanhTien = bd(50000, 30000);
        var giam = OrderService.chiaGiam(thanhTien, BigDecimal.ZERO);
        assertHopLe(thanhTien, BigDecimal.ZERO, giam);
    }

    @Test
    void baDongLamTronXuong() {
        var thanhTien = bd(33333, 33333, 33334);
        var giam = OrderService.chiaGiam(thanhTien, BigDecimal.valueOf(10001));
        assertHopLe(thanhTien, BigDecimal.valueOf(10001), giam);
    }
}

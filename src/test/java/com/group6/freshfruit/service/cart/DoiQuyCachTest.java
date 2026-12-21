package com.group6.freshfruit.service.cart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group6.freshfruit.service.cart.DoiQuyCach.BienThe;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Gợi ý đổi sang gói nặng hơn mà không trả thêm tiền (tính cả phụ phí lô). */
class DoiQuyCachTest {

    private static final BigDecimal NGUONG_LO = new BigDecimal("30");
    private static final BigDecimal PHU_PHI = new BigDecimal("20000");

    private static BienThe goi(long id, String kg, String gia, long ton) {
        return new BienThe(id, new BigDecimal(kg), new BigDecimal(kg), "kg", new BigDecimal(gia), null, ton);
    }

    private static final BienThe GOI_10 = goi(1, "10", "210000", 50);
    private static final BienThe GOI_12 = goi(2, "12", "200000", 50);

    @Test
    void goi12KgKhuyenMaiReHonGoi10KgThiGoiY() {
        var g = DoiQuyCach.chon(GOI_10, 1, List.of(GOI_10, GOI_12), id -> 0, new BigDecimal("10"), NGUONG_LO, PHU_PHI).orElseThrow();
        assertEquals(2L, g.bienThe().skuId());
        assertEquals(0, new BigDecimal("10000").compareTo(g.tietKiem()));
        assertEquals(0, new BigDecimal("2").compareTo(g.themKg()));
    }

    @Test
    void goiNangHonMaDatHonThiKhongGoiY() {
        var goi12Dat = goi(2, "12", "250000", 50);
        assertTrue(DoiQuyCach.chon(GOI_10, 1, List.of(goi12Dat), id -> 0, new BigDecimal("10"), NGUONG_LO, PHU_PHI).isEmpty());
    }

    @Test
    void doiLamGioChamNguongLoMaMatHetPhanReThiKhongGoiY() {
        // Giỏ 28 kg, đổi thêm 2 kg thành 30 kg: rẻ 10.000 nhưng phụ phí lô 20.000.
        assertTrue(DoiQuyCach.xet(GOI_10, 1, GOI_12, 0, new BigDecimal("28"), NGUONG_LO, PHU_PHI).isEmpty());
    }

    @Test
    void khongDuTonChoCaSoGoiDaCoTrongGioThiKhongGoiY() {
        var goi12It = goi(2, "12", "200000", 3);
        assertTrue(DoiQuyCach.xet(GOI_10, 2, goi12It, 2, new BigDecimal("20"), NGUONG_LO, PHU_PHI).isEmpty());
        assertTrue(DoiQuyCach.xet(GOI_10, 2, goi12It, 1, new BigDecimal("20"), NGUONG_LO, PHU_PHI).isPresent());
    }

    @Test
    void nhieuGoiLoiThiChonGoiNangNhat() {
        var goi15 = goi(3, "15", "205000", 50);
        var g = DoiQuyCach.chon(GOI_10, 1, List.of(GOI_12, goi15), id -> 0, new BigDecimal("10"), NGUONG_LO, PHU_PHI).orElseThrow();
        assertEquals(3L, g.bienThe().skuId());
    }
}

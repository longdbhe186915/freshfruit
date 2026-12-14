package com.group6.freshfruit.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TimKiemTest {

    @Test
    void boDauChuanHoaTiengVietVaChuD() {
        assertEquals("tao do my", TimKiem.boDau("Táo Đỏ Mỹ"));
        assertEquals("dang phuong thao", TimKiem.boDau("Đặng Phương Thảo"));
        assertEquals("dua hau khong hat", TimKiem.boDau("Dưa hấu không hạt"));
    }

    @Test
    void khopKhongPhanBietDau() {
        assertTrue(TimKiem.khop("Việt quất nhập khẩu", "viet quat"));
        assertTrue(TimKiem.khop("Đặng Phương Thảo", "dang"));
        assertTrue(TimKiem.khop("Xoài cát Hòa Lộc", "Xoài"));
        assertTrue(TimKiem.khop("Cam sành", "  "));
        assertFalse(TimKiem.khop("Táo đỏ", "chuoi"));
    }

    @Test
    void khopMotTrongNhieuTruong() {
        assertTrue(TimKiem.khopMotTrong("phuong thao", "VC01", "Đặng Phương Thảo"));
        assertFalse(TimKiem.khopMotTrong("le roi", "VC01", "Đặng Phương Thảo"));
    }
}

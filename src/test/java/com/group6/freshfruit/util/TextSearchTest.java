package com.group6.freshfruit.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextSearchTest {

    @Test
    void boDauChuanHoaTiengVietVaChuD() {
        assertEquals("tao do my", TextSearch.boDau("Táo Đỏ Mỹ"));
        assertEquals("dang phuong thao", TextSearch.boDau("Đặng Phương Thảo"));
        assertEquals("dua hau khong hat", TextSearch.boDau("Dưa hấu không hạt"));
    }

    @Test
    void khopKhongPhanBietDau() {
        assertTrue(TextSearch.khop("Việt quất nhập khẩu", "viet quat"));
        assertTrue(TextSearch.khop("Đặng Phương Thảo", "dang"));
        assertTrue(TextSearch.khop("Xoài cát Hòa Lộc", "Xoài"));
        assertTrue(TextSearch.khop("Cam sành", "  "));
        assertFalse(TextSearch.khop("Táo đỏ", "chuoi"));
    }

    @Test
    void khopMotTrongNhieuTruong() {
        assertTrue(TextSearch.khopMotTrong("phuong thao", "VC01", "Đặng Phương Thảo"));
        assertFalse(TextSearch.khopMotTrong("le roi", "VC01", "Đặng Phương Thảo"));
    }
}

package com.group6.freshfruit.dto;

/** Cổng giả lập báo `thanh_cong` hoặc `that_bai`; giá trị khác bị ThanhToanService từ chối (400). */
public record KetQuaGiaLapRequest(String ket_qua) {}

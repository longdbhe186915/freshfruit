package com.group6.freshfruit.dto;

/** Cổng giả lập báo `thanh_cong` hoặc `that_bai`; giá trị khác bị PaymentService từ chối (400). */
public record SimulatedPaymentResultRequest(String ket_qua) {}

package com.group6.freshfruit.dto.order;

/** Tính tạm trước khi đặt: giỏ + địa chỉ + voucher + điểm. Không ghi gì vào DB. */
public record OrderPreviewRequest(Long dia_chi_id, Long voucher_id, Integer diem_su_dung) {}

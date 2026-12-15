package com.group6.freshfruit.dto;

import java.time.LocalDate;

/** Tính tạm trước khi đặt: giỏ + địa chỉ + ngày giao + voucher + điểm. Không ghi gì vào DB. `ngay_giao` trống thì chưa kiểm ngày. */
public record OrderPreviewRequest(Long dia_chi_id, LocalDate ngay_giao, Long voucher_id, Integer diem_su_dung) {}

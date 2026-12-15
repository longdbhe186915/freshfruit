package com.group6.freshfruit.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Một dòng của phiếu mua: sản phẩm, khối lượng, giá, hạn dùng. Ngày thu hoạch bỏ trống thì lấy ngày lập phiếu (cột bắt buộc trong DB). */
public record PurchaseReceiptLineRequest(
        @NotNull Long san_pham_id,
        @NotNull @DecimalMin("0.001") BigDecimal khoi_luong_kg,
        @NotNull @DecimalMin("1") BigDecimal don_gia,
        LocalDate ngay_thu_hoach,
        @NotNull LocalDate han_dung) {}

package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Một dòng của phiếu mua: sản phẩm, khối lượng, giá, hạn dùng. Ngày thu hoạch bỏ trống thì lấy ngày lập phiếu (cột bắt buộc trong DB). */
public record PurchaseReceiptLineRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long san_pham_id,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "0.001", message = "Giá trị phải từ {value} trở lên.") BigDecimal khoi_luong_kg,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") @DecimalMin(value = "1", message = "Giá trị phải từ {value} trở lên.") BigDecimal don_gia,
        LocalDate ngay_thu_hoach,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") LocalDate han_dung) {}

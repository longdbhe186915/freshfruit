package com.group6.freshfruit.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/** Lập phiếu mua (chủ shop). Lô chưa sinh ở đây, chỉ sinh khi nhân viên kiểm chất lượng dòng. Link hợp đồng và ngày nhà cung cấp giao là tuỳ chọn. */
public record PurchaseReceiptRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long ncc_id,
        @NotEmpty(message = "Không được để trống.") @Valid List<PurchaseReceiptLineRequest> dong,
        String hop_dong_url,
        LocalDate han_giao) {

    public PurchaseReceiptRequest(Long ncc_id, List<PurchaseReceiptLineRequest> dong) {
        this(ncc_id, dong, null, null);
    }
}

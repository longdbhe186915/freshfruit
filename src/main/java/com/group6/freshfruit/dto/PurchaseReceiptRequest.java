package com.group6.freshfruit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Lập phiếu mua. Lô chưa sinh ở đây, chỉ sinh khi dòng được kiểm chất lượng. */
public record PurchaseReceiptRequest(
        @NotNull Long ncc_id,
        @NotEmpty @Valid List<PurchaseReceiptLineRequest> dong) {}

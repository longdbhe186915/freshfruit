package com.group6.freshfruit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Lập phiếu mua. Lô chưa sinh ở đây, chỉ sinh khi dòng được kiểm chất lượng. */
public record PhieuMuaRequest(
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long ncc_id,
        @NotEmpty(message = "Không được để trống.") @Valid List<DongPhieuMuaRequest> dong) {}

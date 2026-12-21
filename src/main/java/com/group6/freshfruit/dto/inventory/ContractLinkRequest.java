package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.NotNull;

/** Link hợp đồng mua bán của phiếu mua (Drive). Chuỗi rỗng là xóa link. */
public record ContractLinkRequest(@NotNull String url) {}

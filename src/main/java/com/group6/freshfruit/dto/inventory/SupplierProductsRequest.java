package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Toàn bộ sản phẩm của một nhà cung cấp sau khi sửa (thay thế tập hiện tại). */
public record SupplierProductsRequest(@NotNull List<Long> san_pham_ids) {}

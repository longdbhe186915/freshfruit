package com.group6.freshfruit.dto.review;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Yêu cầu khách hàng gửi đánh giá cho một dòng sản phẩm mua lẻ trong đơn đã hoàn tất. */
public record CreateReviewRequest(
        @NotNull(message = "Thiếu dòng đơn hàng cần đánh giá.") Long dong_don_id,
        @NotNull(message = "Vui lòng chọn số sao từ 1 đến 5.") BigDecimal so_sao,
        String noi_dung) {}

package com.group6.freshfruit.dto.delivery;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

/** Phân công mà kho đã nhìn thấy và xác nhận; giữ nguyên độ chính xác thời gian từ API. */
public record HandoverRequest(@NotNull @Positive Long nhan_vien_id, @NotNull Instant phan_cong_luc) {}

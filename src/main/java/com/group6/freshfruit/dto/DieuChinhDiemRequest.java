package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotNull;

/** Điểm điều chỉnh có dấu: số dương để cộng, số âm để trừ. */
public record DieuChinhDiemRequest(@NotNull(message = "Bắt buộc chọn hoặc nhập.") Integer diem) {}

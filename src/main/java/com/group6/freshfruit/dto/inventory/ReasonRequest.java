package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.Size;

/** Lý do kèm một thao tác (hủy, từ chối đơn...). */
public record ReasonRequest(@Size(max = 500, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ly_do) {}

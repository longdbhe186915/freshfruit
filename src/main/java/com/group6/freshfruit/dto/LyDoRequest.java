package com.group6.freshfruit.dto;

import jakarta.validation.constraints.Size;

/** Lý do kèm một thao tác (hủy, từ chối đơn...). */
public record LyDoRequest(@Size(max = 500) String ly_do) {}

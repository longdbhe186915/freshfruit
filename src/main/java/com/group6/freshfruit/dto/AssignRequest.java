package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotNull;

/** Giao một vận đơn cho nhân viên giao hàng. */
public record AssignRequest(@NotNull Long nhan_vien_id) {}

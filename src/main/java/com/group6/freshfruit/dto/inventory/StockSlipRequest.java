package com.group6.freshfruit.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Lập phiếu kho. Trường nào cần tùy loại: hao hụt (khoi_luong_kg), hủy (sku_id, so_luong), điều chỉnh theo gói (sku_id, so_dem) hoặc điều chỉnh cả lô (khoi_luong_kg là số kg đếm thực, không có sku_id). */
public record StockSlipRequest(
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "hao_hut|huy|dieu_chinh", message = "Định dạng không hợp lệ.") String loai,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long lo_id,
        Long sku_id,
        Integer so_luong,
        BigDecimal khoi_luong_kg,
        Integer so_dem,
        @Size(max = 255, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ly_do) {}

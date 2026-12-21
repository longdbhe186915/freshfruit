package com.group6.freshfruit.dto.inventory;

/** Nhà cung cấp trả về. */
public record SupplierDto(
        Long id,
        String ten,
        String sdt,
        String dia_chi,
        boolean hoat_dong,
        long so_phieu,
        String lan_mua_cuoi,
        String hop_dong_url,
        String ngay_ky,
        String het_han) {}

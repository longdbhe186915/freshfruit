package com.group6.freshfruit.dto.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Thêm / sửa sản phẩm. `loai_cay_id` không bắt buộc: bỏ trống thì giữ loại cây cũ, sản phẩm mới nhận loại cây mặc định. */
public record ProductRequest(
        @NotBlank(message = "Không được để trống.") @Size(max = 150, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ten,
        String mo_ta,
        @NotNull(message = "Bắt buộc chọn hoặc nhập.") Long danh_muc_id,
        Long loai_cay_id,
        List<@Pattern(regexp = "spring|summer|autumn|winter", message = "Định dạng không hợp lệ.") String> mua) {}

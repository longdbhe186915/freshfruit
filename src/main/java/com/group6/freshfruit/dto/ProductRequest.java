package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Thêm / sửa sản phẩm. `loai_cay_id` không bắt buộc: bỏ trống thì giữ loại cây cũ, sản phẩm mới nhận loại cây mặc định. */
public record ProductRequest(
        @NotBlank @Size(max = 150) String ten,
        String mo_ta,
        @NotNull Long danh_muc_id,
        Long loai_cay_id,
        List<@Pattern(regexp = "spring|summer|autumn|winter") String> mua) {}

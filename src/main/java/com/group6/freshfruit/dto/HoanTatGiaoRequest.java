package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Kết quả một lần giao: thành công cần ảnh bằng chứng, thất bại cần lý do. */
public record HoanTatGiaoRequest(
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "success|failed", message = "Định dạng không hợp lệ.") String ket_qua,
        @Pattern(regexp = "customer_absent|wrong_address|refused|other", message = "Định dạng không hợp lệ.") String ly_do_that_bai,
        List<String> anh,
        @Size(max = 1000, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ghi_chu) {}

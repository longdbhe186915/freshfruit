package com.group6.freshfruit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Kết quả một lần giao: thành công cần ảnh bằng chứng, thất bại cần lý do. */
public record CompleteDeliveryRequest(
        @NotBlank @Pattern(regexp = "success|failed") String ket_qua,
        @Pattern(regexp = "customer_absent|wrong_address|refused|other") String ly_do_that_bai,
        List<String> anh,
        @Size(max = 1000) String ghi_chu) {}

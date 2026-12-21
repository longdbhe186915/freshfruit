package com.group6.freshfruit.dto.delivery;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.util.List;

/** Thành công cần ảnh và COD thực thu nếu là đơn COD; thất bại cần lý do. */
public record CompleteDeliveryRequest(
        @NotBlank(message = "Không được để trống.") @Pattern(regexp = "success|failed", message = "Định dạng không hợp lệ.") String ket_qua,
        @Pattern(regexp = "customer_absent|wrong_address|refused|other", message = "Định dạng không hợp lệ.") String ly_do_that_bai,
        List<String> anh,
        @Size(max = 1000, message = "Độ dài không hợp lệ (từ {min} đến {max}).") String ghi_chu,
        @DecimalMin(value = "0", message = "Số tiền COD không được âm.")
        @Digits(integer = 13, fraction = 2, message = "Số tiền COD có tối đa 13 chữ số nguyên và 2 chữ số thập phân.") BigDecimal cod_thu) {}

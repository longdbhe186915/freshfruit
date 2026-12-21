package com.group6.freshfruit.dto.inventory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.math.BigDecimal;
public record ReceiveReturnRequest(@NotEmpty @Size(max=200) List<@Valid Dong> dong, @NotBlank @Size(max=500) String ghi_chu) {
    public record Dong(@NotNull @Positive Long lo_id, @NotNull @Positive Long sku_id,
            @NotNull @DecimalMin("0") @Digits(integer=9,fraction=0) BigDecimal thuc_nhan,
            @NotNull @DecimalMin("0") @Digits(integer=9,fraction=0) BigDecimal dat) {
        public Dong(Long lot,Long sku,int actual,int good){this(lot,sku,BigDecimal.valueOf(actual),BigDecimal.valueOf(good));}
    }
}

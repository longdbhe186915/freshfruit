package com.group6.freshfruit.dto.farm;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Dữ liệu đề xuất, quyết định, thu hoạch, bàn giao, truy xuất. */
public final class HarvestRequest {

    private HarvestRequest() {}

    public record DeXuat(@Size(max = 1000) String note) {}

    public record QuyetDinh(@NotNull @Pattern(regexp = "approved|rejected") String decision_code,
                            @Size(max = 1000) String decision_reason, Boolean final_harvest) {}

    public record ThuHoach(@NotNull Long proposal_id, Long product_id, LocalDate harvested_on,
                           @NotNull LocalDate expires_on, @NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3) BigDecimal quantity_kg,
                           @Size(max = 10) List<@Pattern(regexp = "/uploads/[A-Za-z0-9._-]+") String> photos) {}

    public record NhanKho(@NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 3) BigDecimal received_kg, @Size(max = 255) String rejection_reason) {}


    public record TruyXuat(@NotNull Boolean is_public_trace) {}
}

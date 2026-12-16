package com.group6.freshfruit.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Dữ liệu đề xuất, quyết định, thu hoạch, bàn giao, truy xuất. */
public final class ThuHoachRequest {

    private ThuHoachRequest() {}

    public record DeXuat(@NotBlank @Size(max = 1000) String note) {}

    public record QuyetDinh(@NotNull @Pattern(regexp = "approved|rejected") String decision_code,
                            @Size(max = 1000) String decision_reason) {}

    public record ThuHoach(@NotNull Long proposal_id, @NotNull Long product_id, @NotNull LocalDate harvested_on,
                           @NotNull LocalDate expires_on, @NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3) BigDecimal quantity_kg,
                           @NotNull Boolean final_harvest,
                           @Size(max = 10) List<@Pattern(regexp = "/uploads/[A-Za-z0-9._-]+") String> photos) {}

    public record BanGiao(@NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3) BigDecimal handed_kg,
                          String handed_at, @Size(max = 1000) String condition_note) {}

    public record NhanKho(@NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 3) BigDecimal received_kg, @Size(max = 255) String rejection_reason) {}

    public record AnhTruyXuat(@NotNull List<@NotBlank String> photos) {}

    public record TruyXuat(@NotNull Boolean is_public_trace) {}
}

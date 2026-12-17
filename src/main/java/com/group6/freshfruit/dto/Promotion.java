package com.group6.freshfruit.dto;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/** Một lịch theo SKU. Giờ nhập và lưu trong cấu hình là giờ Việt Nam. */
public record Promotion(
        BigDecimal so_tien_giam, LocalDateTime bat_dau, LocalDateTime ket_thuc, Long chien_dich_id,
        String ten, String phien_ban, LocalDateTime ket_thuc_du_kien) {

    public Promotion {
        // Lịch cũ chưa có phiên bản. Mỗi lần ghi mới đều cấp một UUID riêng.
        if (phien_ban == null) phien_ban = "legacy";
    }

    public Promotion(BigDecimal amount, LocalDateTime from, LocalDateTime until) {
        this(amount, from, until, null);
    }

    public Promotion(BigDecimal amount, LocalDateTime from, LocalDateTime until, Long campaign) {
        this(amount, from, until, campaign, null, null, null);
    }

    public Promotion endEarly(Instant now) {
        if (!active(now))
            throw ApiException.conflict(null, "Chỉ được kết thúc khuyến mãi đang chạy. Vui lòng tải lại danh sách.");
        return new Promotion(so_tien_giam, bat_dau, LocalDateTime.ofInstant(now, TimeUtil.VN),
                chien_dich_id, ten, UUID.randomUUID().toString(), ket_thuc);
    }

    public Instant start() {
        return bat_dau.atZone(TimeUtil.VN).toInstant();
    }

    public Instant end() {
        return ket_thuc.atZone(TimeUtil.VN).toInstant();
    }

    public void validate(BigDecimal price, Instant now) {
        if (so_tien_giam.signum() <= 0 || so_tien_giam.compareTo(price) > 0 || so_tien_giam.stripTrailingZeros().scale() > 0)
            throw ApiException.invalid("so_tien_giam", "Nhập số đồng giảm lớn hơn 0 và không vượt giá gốc.");
        if (!ket_thuc.isAfter(bat_dau) || !end().isAfter(now))
            throw ApiException.invalid("ket_thuc", "Giờ kết thúc phải sau giờ bắt đầu và sau hiện tại.");
    }

    public boolean active(Instant now) {
        return !now.isBefore(start()) && now.isBefore(end());
    }

    public BigDecimal price(BigDecimal original) {
        // Giá gốc có thể được shop điều chỉnh sau khi đặt lịch.
        return original.subtract(so_tien_giam).max(BigDecimal.ZERO);
    }
}

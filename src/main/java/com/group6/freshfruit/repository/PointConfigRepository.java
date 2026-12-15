package com.group6.freshfruit.repository;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Đọc/ghi ba khóa cấu hình điểm trong `app_settings`:
 * `points_earn_per_amount` (VND cho 1 điểm), `points_redeem_value` (VND cho 1 điểm khi trả),
 * `points_max_pct_per_order` (trần % giá trị đơn được trừ bằng điểm).
 *
 * LUỒNG: PointConfigService -> PointConfigRepository -> app_settings. RewardPointService cũng đọc qua đây.
 * LƯU Ý KHI SỬA:
 * - Giá trị nằm ở `value_text` (kiểu text), phải parse; cột `data_type_code` chỉ để mô tả.
 * - Thiếu dòng nào thì dùng mặc định trong docs/DB/database.md §10, không ném lỗi: màn thanh toán
 *   vẫn phải chạy được khi DB chưa seed.
 * - Chỉ ghi ba khóa này, không dùng UPSERT kiểu xóa cả bảng.
 */
@Repository
public class PointConfigRepository {

    /** Tên khóa và giá trị mặc định theo tài liệu DB. */
    public static final String TICH = "points_earn_per_amount";
    public static final String DOI = "points_redeem_value";
    public static final String TRAN_PCT = "points_max_pct_per_order";
    private static final Map<String, BigDecimal> MAC_DINH =
            Map.of(TICH, new BigDecimal("10000"), DOI, new BigDecimal("1000"), TRAN_PCT, new BigDecimal("20"));

    /** Quy tắc đã đọc được; đơn vị VND hoặc %. */
    public record QuyTacDiem(long diemMoiVnd, long vndMoiDiem, int tranPhanTram) {}

    private final JdbcClient jdbc;

    PointConfigRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Đọc ba khóa; thiếu hoặc hỏng thì lấy mặc định. */
    public QuyTacDiem doc(long shopId) {
        Map<String, BigDecimal> values = new LinkedHashMap<>(MAC_DINH);
        jdbc.sql("SELECT setting_key, value_text FROM app_settings WHERE shop_id = ? AND setting_key IN (?, ?, ?)")
                .params(shopId, TICH, DOI, TRAN_PCT)
                .query(rs -> {
                    try {
                        values.put(rs.getString(1), new BigDecimal(rs.getString(2).trim()));
                    } catch (NumberFormatException ignored) {
                        // Giá trị hỏng: giữ mặc định để không chặn thanh toán.
                    }
                });
        return new QuyTacDiem(
                Math.max(1, values.get(TICH).longValue()),
                Math.max(1, values.get(DOI).longValue()),
                Math.min(100, Math.max(0, values.get(TRAN_PCT).intValue())));
    }

    /** Ghi đè một khóa, tạo dòng nếu chưa có. */
    public void ghi(long shopId, String key, BigDecimal value) {
        if (!MAC_DINH.containsKey(key)) throw new IllegalArgumentException("Không phải khóa điểm: " + key);
        int updated = jdbc.sql("UPDATE app_settings SET value_text = ? WHERE shop_id = ? AND setting_key = ?")
                .params(value.toPlainString(), shopId, key).update();
        if (updated == 0) {
            jdbc.sql("""
                    INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                    VALUES (?, ?, ?, ?, ?)""")
                    .params(shopId, key, value.toPlainString(), "decimal", moTa(key)).update();
        }
    }

    /** Giá trị hiện có của một khóa, để kiểm min/max của dòng cấu hình. */
    public Optional<BigDecimal> gioiHan(long shopId, String key, String cot) {
        if (!"min_value".equals(cot) && !"max_value".equals(cot)) throw new IllegalArgumentException(cot);
        return jdbc.sql("SELECT " + cot + " FROM app_settings WHERE shop_id = ? AND setting_key = ?")
                .params(shopId, key).query(BigDecimal.class).optional();
    }

    private static String moTa(String key) {
        return switch (key) {
            case TICH -> "Số VND cần để được 1 điểm";
            case DOI -> "Số VND mà 1 điểm được trừ khi thanh toán";
            default -> "Trần phần trăm giá trị đơn được trừ bằng điểm";
        };
    }
}

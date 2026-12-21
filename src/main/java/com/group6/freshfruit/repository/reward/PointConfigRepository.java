package com.group6.freshfruit.repository.reward;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Đọc/ghi cấu hình điểm và hạng thành viên trong `app_settings`:
 * `points_earn_per_amount` (VND cho 1 điểm), `points_redeem_value` (VND cho 1 điểm khi trả),
 * `points_max_pct_per_order` (trần % giá trị đơn được trừ bằng điểm), ngưỡng và hệ số hạng.
 *
 * LUỒNG: PointConfigService -> PointConfigRepository -> app_settings. RewardPointService cũng đọc qua đây.
 * LƯU Ý KHI SỬA:
 * - Giá trị nằm ở `value_text` (kiểu text), phải parse; cột `data_type_code` chỉ để mô tả.
 * - Thiếu dòng nào thì dùng mặc định trong docs/DB/database.md §10, không ném lỗi: màn thanh toán
 *   vẫn phải chạy được khi DB chưa seed.
 * - Không dùng UPSERT kiểu xóa cả bảng; mỗi khóa được ghi độc lập trong transaction của service.
 */
@Repository
public class PointConfigRepository {

    /** Tên khóa và giá trị mặc định theo tài liệu DB. */
    public static final String TICH = "points_earn_per_amount";
    public static final String DOI = "points_redeem_value";
    public static final String TRAN_PCT = "points_max_pct_per_order";
    private static final String MEMBER_MULTIPLIER = "points_tier_member_multiplier";
    private static final String SILVER_MIN = "points_tier_silver_min_points";
    private static final String SILVER_MULTIPLIER = "points_tier_silver_multiplier";
    private static final String GOLD_MIN = "points_tier_gold_min_points";
    private static final String GOLD_MULTIPLIER = "points_tier_gold_multiplier";
    private static final String DIAMOND_MIN = "points_tier_diamond_min_points";
    private static final String DIAMOND_MULTIPLIER = "points_tier_diamond_multiplier";
    private static final Map<String, BigDecimal> MAC_DINH = macDinh();

    public record HangDiem(String ma, String ten, long diemToiThieu, BigDecimal heSo) {}

    /** Quy tắc đã đọc được; đơn vị VND, %, điểm xét hạng hoặc hệ số. */
    public record QuyTacDiem(long diemMoiVnd, long vndMoiDiem, int tranPhanTram,
                             List<HangDiem> hangThanhVien) {
        public QuyTacDiem(long diemMoiVnd, long vndMoiDiem, int tranPhanTram) {
            this(diemMoiVnd, vndMoiDiem, tranPhanTram, macDinhHang());
        }
    }

    private final JdbcClient jdbc;

    PointConfigRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Đọc cấu hình; khóa chưa được khởi tạo dùng mặc định, giá trị đã lưu sai thì báo lỗi. */
    public QuyTacDiem doc(long shopId) {
        Map<String, BigDecimal> values = new LinkedHashMap<>(MAC_DINH);
        List<String> keys = List.copyOf(MAC_DINH.keySet());
        List<Object> params = new ArrayList<>();
        params.add(shopId);
        params.addAll(keys);
        String placeholders = String.join(", ", Collections.nCopies(keys.size(), "?"));
        jdbc.sql("SELECT setting_key, value_text FROM app_settings WHERE shop_id = ? AND setting_key IN (" + placeholders + ")")
                .params(params.toArray())
                .query(rs -> {
                    try {
                        values.put(rs.getString(1), new BigDecimal(rs.getString(2).trim()));
                    } catch (NumberFormatException ex) {
                        throw new IllegalStateException("Cấu hình điểm không hợp lệ: " + rs.getString(1), ex);
                    }
                });
        List<HangDiem> tiers = taoHang(values);
        return new QuyTacDiem(
                Math.max(1, values.get(TICH).longValue()),
                Math.max(1, values.get(DOI).longValue()),
                Math.min(100, Math.max(0, values.get(TRAN_PCT).intValue())),
                tiers);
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

    public void ghiHang(long shopId, String ma, long diemToiThieu, BigDecimal heSo) {
        switch (ma) {
            case "member" -> ghi(shopId, MEMBER_MULTIPLIER, heSo);
            case "silver" -> {
                ghi(shopId, SILVER_MIN, BigDecimal.valueOf(diemToiThieu));
                ghi(shopId, SILVER_MULTIPLIER, heSo);
            }
            case "gold" -> {
                ghi(shopId, GOLD_MIN, BigDecimal.valueOf(diemToiThieu));
                ghi(shopId, GOLD_MULTIPLIER, heSo);
            }
            case "diamond" -> {
                ghi(shopId, DIAMOND_MIN, BigDecimal.valueOf(diemToiThieu));
                ghi(shopId, DIAMOND_MULTIPLIER, heSo);
            }
            default -> throw new IllegalArgumentException("Hạng điểm không hợp lệ: " + ma);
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
            case TRAN_PCT -> "Trần phần trăm giá trị đơn được trừ bằng điểm";
            case MEMBER_MULTIPLIER -> "Hệ số tích điểm hạng Thành viên";
            case SILVER_MIN -> "Điểm xét hạng tối thiểu của hạng Bạc";
            case SILVER_MULTIPLIER -> "Hệ số tích điểm hạng Bạc";
            case GOLD_MIN -> "Điểm xét hạng tối thiểu của hạng Vàng";
            case GOLD_MULTIPLIER -> "Hệ số tích điểm hạng Vàng";
            case DIAMOND_MIN -> "Điểm xét hạng tối thiểu của hạng Kim Cương";
            default -> "Hệ số tích điểm hạng Kim Cương";
        };
    }

    private static Map<String, BigDecimal> macDinh() {
        Map<String, BigDecimal> defaults = new LinkedHashMap<>();
        defaults.put(TICH, new BigDecimal("10000"));
        defaults.put(DOI, new BigDecimal("1000"));
        defaults.put(TRAN_PCT, new BigDecimal("20"));
        defaults.put(MEMBER_MULTIPLIER, new BigDecimal("1.0"));
        defaults.put(SILVER_MIN, new BigDecimal("500"));
        defaults.put(SILVER_MULTIPLIER, new BigDecimal("1.2"));
        defaults.put(GOLD_MIN, new BigDecimal("1000"));
        defaults.put(GOLD_MULTIPLIER, new BigDecimal("1.5"));
        defaults.put(DIAMOND_MIN, new BigDecimal("2000"));
        defaults.put(DIAMOND_MULTIPLIER, new BigDecimal("2.0"));
        return Collections.unmodifiableMap(defaults);
    }

    private static List<HangDiem> macDinhHang() {
        return List.of(
                new HangDiem("member", "Thành viên", 0, new BigDecimal("1.0")),
                new HangDiem("silver", "Bạc", 500, new BigDecimal("1.2")),
                new HangDiem("gold", "Vàng", 1000, new BigDecimal("1.5")),
                new HangDiem("diamond", "Kim Cương", 2000, new BigDecimal("2.0")));
    }

    private static List<HangDiem> taoHang(Map<String, BigDecimal> values) {
        long silverMin = diemToiThieu(SILVER_MIN, values.get(SILVER_MIN));
        long goldMin = diemToiThieu(GOLD_MIN, values.get(GOLD_MIN));
        long diamondMin = diemToiThieu(DIAMOND_MIN, values.get(DIAMOND_MIN));
        if (!(silverMin > 0 && goldMin > silverMin && diamondMin > goldMin)) {
            throw new IllegalStateException("Ngưỡng điểm hạng phải tăng nghiêm ngặt.");
        }
        return List.of(
                new HangDiem("member", "Thành viên", 0, heSo(MEMBER_MULTIPLIER, values.get(MEMBER_MULTIPLIER))),
                new HangDiem("silver", "Bạc", silverMin, heSo(SILVER_MULTIPLIER, values.get(SILVER_MULTIPLIER))),
                new HangDiem("gold", "Vàng", goldMin, heSo(GOLD_MULTIPLIER, values.get(GOLD_MULTIPLIER))),
                new HangDiem("diamond", "Kim Cương", diamondMin, heSo(DIAMOND_MULTIPLIER, values.get(DIAMOND_MULTIPLIER))));
    }

    private static long diemToiThieu(String key, BigDecimal value) {
        try {
            long points = value.longValueExact();
            if (points < 0) throw new ArithmeticException();
            return points;
        } catch (ArithmeticException ex) {
            throw new IllegalStateException("Cấu hình điểm không hợp lệ: " + key, ex);
        }
    }

    private static BigDecimal heSo(String key, BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        if (value.compareTo(new BigDecimal("0.01")) < 0 || value.compareTo(BigDecimal.TEN) > 0
                || normalized.scale() > 2) {
            throw new IllegalStateException("Cấu hình điểm không hợp lệ: " + key);
        }
        return value;
    }

}

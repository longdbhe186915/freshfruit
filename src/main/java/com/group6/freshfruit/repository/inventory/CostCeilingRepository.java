package com.group6.freshfruit.repository.inventory;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Giá vốn tối đa (đồng mỗi kg, cùng đơn vị với lots.unit_cost_per_kg) của từng biến thể, lưu ở app_settings khóa `cost_ceiling_variant_{id}`.
 * Chỉ để cảnh báo chủ shop trước khi duyệt đơn; không chặn bán và không ghi vào sổ kho.
 */
@Repository
public class CostCeilingRepository {

    static final String PREFIX = "cost_ceiling_variant_";

    private final JdbcClient jdbc;

    CostCeilingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> variantShop(long variantId) {
        return jdbc.sql("SELECT p.shop_id FROM product_variants v JOIN products p ON p.id = v.product_id WHERE v.id = ?")
                .param(variantId).query(Long.class).optional();
    }

    public Map<Long, BigDecimal> byVariant(long shopId) {
        var out = new HashMap<Long, BigDecimal>();
        jdbc.sql("SELECT setting_key, value_text FROM app_settings WHERE shop_id = ? AND setting_key LIKE 'cost_ceiling_variant_%'")
                .param(shopId).query((rs, n) -> {
                    String key = rs.getString(1), value = rs.getString(2);
                    if (key.startsWith(PREFIX) && value != null && value.matches("[0-9]+([.][0-9]+)?")) {
                        out.put(Long.parseLong(key.substring(PREFIX.length())), new BigDecimal(value));
                    }
                    return null;
                }).list();
        return out;
    }

    /** null là bỏ giá trần; chỉ xóa đúng một dòng. */
    public void save(long shopId, long variantId, BigDecimal vnd) {
        String key = PREFIX + variantId;
        if (vnd == null) {
            jdbc.sql("DELETE FROM app_settings WHERE shop_id = ? AND setting_key = ?").params(shopId, key).update();
            return;
        }
        jdbc.sql("""
                INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
                VALUES (?, ?, ?, 'decimal', 'Giá vốn tối đa mỗi kg của biến thể (đồng), cảnh báo khi duyệt đơn')
                ON DUPLICATE KEY UPDATE value_text = ?""")
                .params(shopId, key, vnd.toPlainString(), vnd.toPlainString()).update();
    }
}

package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.VariantPrice;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Giá bán. Giá hiện hành do view v_current_prices tính. */
public interface VariantPriceRepository extends JpaRepository<VariantPrice, Long> {

    String LEGACY_JOIN = """
             LEFT JOIN app_settings promo ON promo.shop_id = p.shop_id
                AND promo.setting_key = CONCAT('promotion_variant_', v.id)
            """;

    // Một dòng cho mỗi SKU để nhiều lịch không nhân số dòng giỏ hoặc sản phẩm.
    String PROMOTION_JOIN = """
            LEFT JOIN (
                SELECT shop_id, SUBSTRING_INDEX(setting_key, '_', -1) AS sku_id,
                       CAST(JSON_ARRAYAGG(CAST(value_text AS JSON)) AS CHAR CHARACTER SET utf8mb4) AS value_text
                FROM app_settings
                WHERE setting_key REGEXP '^promotion_(variant|event)_'
                GROUP BY shop_id, SUBSTRING_INDEX(setting_key, '_', -1)
            ) promo ON promo.shop_id = p.shop_id AND promo.sku_id = v.id
            """;

    // Khóa trước lần đọc đầu tiên để hai yêu cầu chọn hai SKU của cùng sản phẩm vẫn tuần tự.
    @Query(value = """
            SELECT s.id FROM shops s JOIN users u ON u.shop_id = s.id WHERE u.email = :email FOR UPDATE
            """, nativeQuery = true)
    Optional<Long> lockShop(@Param("email") String email);

    interface ScheduleRow {
        String getSettingKey();
        String getPromotion();
        Long getVariantId();
        Long getProductId();
    }

    /** Mọi lịch khuyến mãi của cửa hàng, gồm cả lịch sử. */
    @Query(value = """
            SELECT a.setting_key AS settingKey, a.value_text AS promotion, v.id AS variantId, v.product_id AS productId
            FROM app_settings a JOIN product_variants v ON v.id =
                CASE WHEN LEFT(a.setting_key, 18) = 'promotion_history_'
                     THEN SUBSTRING_INDEX(SUBSTRING_INDEX(a.setting_key, '_', -2), '_', 1)
                     ELSE SUBSTRING_INDEX(a.setting_key, '_', -1) END
            JOIN products p ON p.id = v.product_id AND p.shop_id = a.shop_id
            WHERE a.shop_id = :shop AND a.setting_key REGEXP '^promotion_(variant|event|history)_'
            ORDER BY a.id
            """, nativeQuery = true)
    List<ScheduleRow> schedules(@Param("shop") long shop);

    /** Thêm dòng khuyến mãi theo sự kiện. */
    @Modifying
    @Query(value = """
            INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
            VALUES (:shop, :key, :value, 'text', 'Khuyến mãi theo sự kiện')
            """, nativeQuery = true)
    int insertEventLine(@Param("shop") long shop, @Param("key") String key, @Param("value") String value);

    /** Sửa dòng khuyến mãi theo sự kiện. */
    @Modifying
    @Query(value = "UPDATE app_settings SET value_text = :value WHERE shop_id = :shop AND setting_key = :key", nativeQuery = true)
    int updateEventLine(@Param("shop") long shop, @Param("key") String key, @Param("value") String value);

    /** Xóa dòng khuyến mãi theo sự kiện. */
    @Modifying
    @Query(value = "DELETE FROM app_settings WHERE shop_id = :shop AND setting_key = :key", nativeQuery = true)
    int deleteEventLine(@Param("shop") long shop, @Param("key") String key);

    // Khóa cả SKU để hai lần tạo lịch đầu tiên không ghi đè nhau.
    @Query(value = """
            SELECT v.id AS variantId, p.id AS productId, cp.price AS price, promo.value_text AS promotion
            FROM product_variants v
            JOIN products p ON p.id = v.product_id
            LEFT JOIN v_current_prices cp ON cp.variant_id = v.id
            """ + LEGACY_JOIN + " WHERE v.id = :id AND p.shop_id = :shop FOR UPDATE", nativeQuery = true)
    Optional<CurrentPriceRow> lockPromotion(@Param("shop") long shop, @Param("id") long id);

    /** Thêm hoặc ghi đè lịch giảm giá của biến thể. */
    @Modifying
    @Query(value = """
            INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
            VALUES (:shop, CONCAT('promotion_variant_', :id), :schedule, 'text', 'Lịch giảm giá theo quy cách')
            ON DUPLICATE KEY UPDATE value_text = :schedule
            """, nativeQuery = true)
    int savePromotion(@Param("shop") long shop, @Param("id") long id, @Param("schedule") String schedule);

    /** Chuyển lịch đã kết thúc sang lịch sử. */
    @Modifying
    @Query(value = """
            UPDATE app_settings SET setting_key = CONCAT('promotion_history_', :id, '_', id)
            WHERE shop_id = :shop AND setting_key = CONCAT('promotion_variant_', :id)
            """, nativeQuery = true)
    int archivePromotion(@Param("shop") long shop, @Param("id") long id);

    /** Xóa lịch giảm giá của biến thể. */
    @Modifying
    @Query(value = "DELETE FROM app_settings WHERE shop_id = :shop AND setting_key = CONCAT('promotion_variant_', :id)", nativeQuery = true)
    int removePromotion(@Param("shop") long shop, @Param("id") long id);

    /** Giá gốc hiện hành và lịch giảm theo quy cách. */
    @Query(value = """
            SELECT cp.variant_id AS variantId, p.id AS productId, cp.price AS price, promo.value_text AS promotion
            FROM v_current_prices cp
            JOIN product_variants v ON v.id = cp.variant_id
            JOIN products p ON p.id = v.product_id
            """ + PROMOTION_JOIN + " WHERE cp.variant_id IN (:ids)", nativeQuery = true)
    List<CurrentPriceRow> currentPrices(@Param("ids") List<Long> variantIds);

    interface CurrentPriceRow {
        Long getVariantId();
        Long getProductId();
        BigDecimal getPrice();
        String getPromotion();
    }

    /** Thời điểm lấy theo giờ DB để khớp view; người đổi tra theo email đăng nhập. */
    @Modifying
    @Query(value = """
            INSERT INTO variant_prices (variant_id, price, effective_from, changed_by)
            SELECT :variantId, :price, NOW(3), id FROM users WHERE email = :email""", nativeQuery = true)
    void add(@Param("variantId") Long variantId, @Param("price") BigDecimal price, @Param("email") String email);

    /** Lịch sử giá của sản phẩm, mới nhất trước, kèm giá cũ và người đổi. */
    @Query(value = """
            SELECT DATE_FORMAT(vp.effective_from, '%Y-%m-%dT%H:%i:%s') AS thoiDiem, v.sku AS sku, u.full_name AS nguoiDoi, vp.price AS giaMoi,
                   LAG(vp.price) OVER (PARTITION BY vp.variant_id ORDER BY vp.effective_from) AS giaCu
            FROM variant_prices vp
            JOIN product_variants v ON v.id = vp.variant_id
            JOIN users u ON u.id = vp.changed_by
            WHERE v.product_id = :productId ORDER BY vp.effective_from DESC""", nativeQuery = true)
    List<PriceRow> history(@Param("productId") Long productId);

    interface PriceRow {
        String getThoiDiem(); // chuỗi đúng giờ DB ghi, không đổi múi giờ
        String getSku();
        String getNguoiDoi();
        BigDecimal getGiaMoi();
        BigDecimal getGiaCu();
    }
}

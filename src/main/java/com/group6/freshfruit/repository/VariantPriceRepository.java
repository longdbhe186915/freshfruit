package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.VariantPrice;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Giá bán. Giá hiện hành do view v_current_prices tính. */
public interface VariantPriceRepository extends JpaRepository<VariantPrice, Long> {

    String PROMOTION_JOIN = """
             LEFT JOIN app_settings promo ON promo.shop_id = p.shop_id
                AND promo.setting_key = CONCAT('promotion_variant_', v.id)
            """;

    // Khóa cả SKU để hai lần tạo lịch đầu tiên không ghi đè nhau.
    @Query(value = """
            SELECT v.id AS variantId, cp.price AS price, promo.value_text AS promotion
            FROM product_variants v
            JOIN products p ON p.id = v.product_id
            LEFT JOIN v_current_prices cp ON cp.variant_id = v.id
            """ + PROMOTION_JOIN + " WHERE v.id = :id AND p.shop_id = :shop FOR UPDATE", nativeQuery = true)
    Optional<CurrentPriceRow> lockPromotion(@Param("shop") long shop, @Param("id") long id);

    @Modifying
    @Query(value = """
            INSERT INTO app_settings (shop_id, setting_key, value_text, data_type_code, description)
            VALUES (:shop, CONCAT('promotion_variant_', :id), :schedule, 'text', 'Lịch giảm giá theo quy cách')
            ON DUPLICATE KEY UPDATE value_text = :schedule
            """, nativeQuery = true)
    int savePromotion(@Param("shop") long shop, @Param("id") long id, @Param("schedule") String schedule);

    @Modifying
    @Query(value = """
            UPDATE app_settings SET setting_key = CONCAT('promotion_history_', :id, '_', id)
            WHERE shop_id = :shop AND setting_key = CONCAT('promotion_variant_', :id)
            """, nativeQuery = true)
    int archivePromotion(@Param("shop") long shop, @Param("id") long id);

    @Modifying
    @Query(value = "DELETE FROM app_settings WHERE shop_id = :shop AND setting_key = CONCAT('promotion_variant_', :id)", nativeQuery = true)
    int removePromotion(@Param("shop") long shop, @Param("id") long id);

    /** Giá gốc hiện hành và lịch giảm theo quy cách. */
    @Query(value = """
            SELECT cp.variant_id AS variantId, cp.price AS price, promo.value_text AS promotion
            FROM v_current_prices cp
            JOIN product_variants v ON v.id = cp.variant_id
            JOIN products p ON p.id = v.product_id
            """ + PROMOTION_JOIN + " WHERE cp.variant_id IN (:ids)", nativeQuery = true)
    List<CurrentPriceRow> currentPrices(@Param("ids") List<Long> variantIds);

    interface CurrentPriceRow {
        Long getVariantId();
        BigDecimal getPrice();
        String getPromotion();
    }

    /** Thời điểm lấy theo giờ DB để khớp view; người đổi tra theo email đăng nhập. */
    @Modifying
    @Query(value = """
            INSERT INTO variant_prices (variant_id, price, effective_from, changed_by)
            SELECT :variantId, :price, NOW(3), id FROM users WHERE email = :email""", nativeQuery = true)
    void add(@Param("variantId") Long variantId, @Param("price") BigDecimal price, @Param("email") String email);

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

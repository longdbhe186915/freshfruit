package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.ProductVariant;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Đọc/ghi biến thể. */
public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    /** Mọi biến thể, nạp sẵn sản phẩm và đơn vị. */
    @Override
    @EntityGraph(attributePaths = {"product", "unit"})
    List<ProductVariant> findAll(Sort sort);

    /** Biến thể của một sản phẩm. */
    @EntityGraph(attributePaths = {"product", "unit"})
    List<ProductVariant> findByProduct_IdOrderById(Long productId);

    interface SellingCountRow {
        Long getProductId();
        Long getSellingCount();
    }

    /** Số biến thể đang bán của từng sản phẩm. */
    @Query("SELECT v.product.id AS productId, COUNT(v) AS sellingCount FROM ProductVariant v "
            + "WHERE v.product.id IN :ids AND v.statusCode='on_sale' GROUP BY v.product.id")
    List<SellingCountRow> sellingCounts(@Param("ids") List<Long> productIds);

    interface UsageRow {
        Long getVariantId();
        Long getUsageCount();
    }

    /** Số dòng phiếu kho và đơn hàng đã dùng từng biến thể. */
    @Query(value = """
            SELECT v.id AS variantId,
                   (SELECT COUNT(*) FROM stock_document_lines s WHERE s.variant_id=v.id)
                 + (SELECT COUNT(*) FROM order_items i WHERE i.variant_id=v.id) AS usageCount
            FROM product_variants v WHERE v.id IN (:ids)
            """, nativeQuery = true)
    List<UsageRow> usageCounts(@Param("ids") List<Long> variantIds);

    /** Số ngày cảnh báo sắp hết hạn của cửa hàng, mặc định 2. */
    @Query(value = "SELECT COALESCE(fn_setting_int(:shop, 'expiry_warning_days'), 2)", nativeQuery = true)
    int expiryWarningDays(@Param("shop") long shop);

    /** Biến thể của cửa hàng; productId null là lấy tất cả. */
    @Query("SELECT v FROM ProductVariant v JOIN FETCH v.product p JOIN FETCH p.category JOIN FETCH v.unit WHERE p.shopId = :shop "
            + "AND (:productId IS NULL OR p.id = :productId) ORDER BY v.id")
    List<ProductVariant> forShop(@Param("shop") long shop, @Param("productId") Long productId);

    /** Lấy biến thể đang bán của toàn bộ danh sách sản phẩm trong một lượt. */
    @Query("SELECT v FROM ProductVariant v JOIN FETCH v.unit "
            + "WHERE v.product.id IN :productIds AND v.statusCode = 'on_sale' ORDER BY v.id")
    List<ProductVariant> findSellingByProductIds(@Param("productIds") List<Long> productIds);

    /**
     * Tồn khả dụng theo từng biến thể (khớp công thức CartRepository.CON_BAN):
     * gói đã đóng còn rảnh + số gói đóng thêm được từ kg thô của lô đạt còn hạn.
     */
    @Query(value = """
            SELECT v.id AS variantId,
                   COALESCE((SELECT SUM(COALESCE(s.available, 0)
                                        + IF(lt.unit_cost_per_kg IS NULL, 0,
                                             FLOOR(fn_lot_raw_kg(lt.id) / (v.quantity * wu.factor_to_kg))))
                             FROM lots lt
                             JOIN weight_units wu ON wu.id = v.weight_unit_id
                             LEFT JOIN v_stock_by_lot_variant s ON s.lot_id = lt.id AND s.variant_id = v.id
                             WHERE lt.product_id = v.product_id
                               AND lt.status_code = 'passed' AND lt.sales_paused = 0
                               AND lt.expires_on >= DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR)), 0) AS available
            FROM product_variants v
            WHERE v.id IN (:ids)""", nativeQuery = true)
    List<SellableRow> sellableByVariantIds(@Param("ids") List<Long> ids);

    interface SellableRow {
        Long getVariantId();
        Long getAvailable();
    }

    /** Số biến thể của sản phẩm, kể cả đã ngừng. */
    long countByProduct_Id(Long productId);

    /** Số biến thể của sản phẩm theo trạng thái. */
    long countByProduct_IdAndStatusCode(Long productId, String statusCode);

    /** Biến thể đã vào phiếu kho hoặc đơn hàng thì không được đổi số lượng và đơn vị. */
    @Query(value = """
            SELECT (SELECT COUNT(*) FROM stock_document_lines WHERE variant_id = :id)
                 + (SELECT COUNT(*) FROM order_items WHERE variant_id = :id)""", nativeQuery = true)
    long usageCount(@Param("id") Long variantId);

    interface SellableLot {
        long getVariantId();
        long getLotId();
        LocalDate getExpiry();
        long getPacked();
        BigDecimal getRawKg();
        BigDecimal getPackKg();
    }

    /** Các lô còn bán được của từng biến thể, lô gần hết hạn trước. */
    @Query(value = """
            SELECT v.id AS variantId, lt.id AS lotId, lt.expires_on AS expiry,
                   GREATEST(0, COALESCE(s.available, 0)) AS packed,
                   CASE WHEN lt.unit_cost_per_kg IS NULL THEN 0
                        ELSE GREATEST(0, COALESCE(fn_lot_raw_kg(lt.id), 0)) END AS rawKg,
                   v.quantity * wu.factor_to_kg AS packKg
            FROM product_variants v
            JOIN products p ON p.id = v.product_id
            JOIN weight_units wu ON wu.id = v.weight_unit_id
            JOIN lots lt ON lt.product_id = p.id
            LEFT JOIN v_stock_by_lot_variant s ON s.lot_id = lt.id AND s.variant_id = v.id
            WHERE v.id IN :ids AND p.status_code = 'on_sale' AND v.status_code = 'on_sale'
              AND lt.status_code = 'passed' AND lt.sales_paused = 0 AND lt.expires_on >= :today
            ORDER BY lt.expires_on, lt.id, v.id
            """, nativeQuery = true)
    List<SellableLot> sellableLots(@Param("ids") List<Long> ids, @Param("today") LocalDate today);
}
